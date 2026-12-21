package br.com.biminspector.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import br.com.biminspector.common.PayloadTooLargeException;
import br.com.biminspector.project.ProjectNotFoundException;
import br.com.biminspector.project.ProjectRepository;
import br.com.biminspector.storage.ObjectStorage;

/**
 * Recebe modelos IFC: valida nome, tamanho e conteúdo, grava o arquivo no armazenamento de
 * objetos e registra os metadados.
 */
@Service
@Transactional(readOnly = true)
public class IfcModelService {

    static final String CONTENT_TYPE = "application/x-step";
    private static final int MAX_FILENAME_LENGTH = 255;
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("uploadedAt"), Sort.Order.asc("id"));

    private final IfcModelRepository repository;
    private final ProjectRepository projects;
    private final ObjectStorage storage;
    private final ModelUploadProperties properties;

    public IfcModelService(IfcModelRepository repository, ProjectRepository projects, ObjectStorage storage,
            ModelUploadProperties properties) {
        this.repository = repository;
        this.projects = projects;
        this.storage = storage;
        this.properties = properties;
    }

    /**
     * Sem transação em volta: o envio ao armazenamento pode demorar e não deve segurar uma
     * conexão do banco. O registro só é gravado depois que o arquivo está no bucket.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public IfcModelResponse upload(UUID projectId, MultipartFile file) {
        if (!projects.existsById(projectId)) {
            throw new ProjectNotFoundException(projectId);
        }
        String filename = validateFilename(file.getOriginalFilename());
        long size = file.getSize();
        validateSize(size);
        String schema = inspectContent(file, size);

        UUID id = UUID.randomUUID();
        String key = "projects/" + projectId + "/models/" + id + ".ifc";
        AtomicReference<MessageDigest> digest = new AtomicReference<>();
        storage.put(key, () -> {
            MessageDigest sha256 = sha256();
            digest.set(sha256);
            return new DigestInputStream(open(file), sha256);
        }, size, CONTENT_TYPE, Map.of("project-id", projectId.toString(), "model-id", id.toString()));
        String checksum = HexFormat.of().formatHex(digest.get().digest());

        try {
            IfcModel saved = repository.saveAndFlush(
                    new IfcModel(id, projectId, filename, size, checksum, schema, key));
            return IfcModelResponse.from(saved);
        } catch (RuntimeException e) {
            storage.deleteQuietly(key);
            if (e instanceof DataIntegrityViolationException && !projects.existsById(projectId)) {
                // O projeto foi excluído durante o envio.
                throw new ProjectNotFoundException(projectId);
            }
            throw e;
        }
    }

    public IfcModelResponse get(UUID id) {
        return repository.findById(id)
                .map(IfcModelResponse::from)
                .orElseThrow(() -> new IfcModelNotFoundException(id));
    }

    /** Modelos do projeto, do mais recente para o mais antigo. */
    public Page<IfcModelResponse> list(UUID projectId, Pageable pageable) {
        if (!projects.existsById(projectId)) {
            throw new ProjectNotFoundException(projectId);
        }
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), NEWEST_FIRST);
        return repository.findByProjectId(projectId, sorted).map(IfcModelResponse::from);
    }

    /**
     * Agenda a remoção dos arquivos do projeto para depois do commit da transação atual. Os
     * registros saem junto com o projeto (ON DELETE CASCADE).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteFilesAfterCommit(UUID projectId) {
        List<String> keys = repository.findStorageKeysByProjectId(projectId);
        if (keys.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                keys.forEach(storage::deleteQuietly);
            }
        });
    }

    static String validateFilename(String original) {
        if (original == null || original.isBlank()) {
            throw new InvalidIfcFileException("O arquivo enviado não tem nome");
        }
        // Alguns navegadores mandam o caminho completo; fica só o nome.
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "")
                .strip();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".ifczip") || lower.endsWith(".ifcxml")) {
            throw new InvalidIfcFileException(
                    "Ainda não aceitamos .ifczip nem .ifcxml. Envie o modelo em .ifc (STEP).");
        }
        if (!lower.endsWith(".ifc") || lower.length() == ".ifc".length()) {
            throw new InvalidIfcFileException("Envie um arquivo com extensão .ifc");
        }
        if (name.length() > MAX_FILENAME_LENGTH) {
            throw new InvalidIfcFileException(
                    "O nome do arquivo deve ter no máximo " + MAX_FILENAME_LENGTH + " caracteres");
        }
        return name;
    }

    private void validateSize(long size) {
        if (size <= 0) {
            throw new InvalidIfcFileException("O arquivo está vazio");
        }
        DataSize max = properties.maxFileSize();
        if (size > max.toBytes()) {
            throw new PayloadTooLargeException("O arquivo tem " + megabytes(size) + " MB e o limite é "
                    + megabytes(max.toBytes()) + " MB");
        }
    }

    private String inspectContent(MultipartFile file, long size) {
        int headLimit = (int) Math.min(size, properties.maxHeaderSize().toBytes());
        try (InputStream in = file.getInputStream()) {
            String schema = IfcFileInspector.inspectHeader(in.readNBytes(headLimit), size > headLimit);
            try (InputStream tail = file.getInputStream()) {
                tail.skipNBytes(Math.max(0, size - IfcFileInspector.TAIL_SIZE));
                IfcFileInspector.inspectTrailer(tail.readAllBytes());
            }
            return schema;
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler o arquivo enviado", e);
        }
    }

    private static InputStream open(MultipartFile file) {
        try {
            return file.getInputStream();
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler o arquivo enviado", e);
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String megabytes(long bytes) {
        return String.format(Locale.ROOT, "%.1f", bytes / (1024.0 * 1024.0)).replace('.', ',');
    }
}
