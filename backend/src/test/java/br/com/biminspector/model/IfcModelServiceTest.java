package br.com.biminspector.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.util.HexFormat;
import java.security.MessageDigest;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;

import br.com.biminspector.common.PayloadTooLargeException;
import br.com.biminspector.project.ProjectNotFoundException;
import br.com.biminspector.project.ProjectRepository;
import br.com.biminspector.storage.ObjectStorage;
import software.amazon.awssdk.http.ContentStreamProvider;

class IfcModelServiceTest {

    private static final UUID PROJECT = UUID.fromString("0b6f3f43-9d0a-4f5e-8f2a-3c1d2e4b5a69");

    private final IfcModelRepository repository = mock(IfcModelRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ObjectStorage storage = mock(ObjectStorage.class);
    private IfcModelService service;
    private byte[] ifc;

    @BeforeEach
    void setUp() throws IOException {
        service = new IfcModelService(repository, projects, storage,
                new ModelUploadProperties(DataSize.ofKilobytes(4), DataSize.ofKilobytes(64)));
        when(projects.existsById(PROJECT)).thenReturn(true);
        try (InputStream in = new ClassPathResource("ifc/minimal-ifc4.ifc").getInputStream()) {
            ifc = in.readAllBytes();
        }
    }

    @Test
    void storesTheFileAndRecordsItsMetadata() throws Exception {
        byte[][] sent = new byte[1][];
        doAnswer(invocation -> {
            ContentStreamProvider provider = invocation.getArgument(1);
            // O SDK pode abrir o conteúdo mais de uma vez; a soma deve sair do último envio completo.
            provider.newStream().readNBytes(10);
            sent[0] = provider.newStream().readAllBytes();
            return null;
        }).when(storage).put(anyString(), any(), anyLong(), anyString(), any());
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        IfcModelResponse response = service.upload(PROJECT, file("C:\\Projetos\\Aurora ARQ.IFC", ifc));

        assertThat(sent[0]).isEqualTo(ifc);
        assertThat(response.originalFilename()).isEqualTo("Aurora ARQ.IFC");
        assertThat(response.ifcSchema()).isEqualTo("IFC4");
        assertThat(response.sizeBytes()).isEqualTo(ifc.length);
        assertThat(response.sha256()).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ifc)));
        assertThat(response.status()).isEqualTo(IfcModelStatus.UPLOADED);
        verify(storage).put(eq("projects/" + PROJECT + "/models/" + response.id() + ".ifc"), any(),
                eq((long) ifc.length), eq("application/x-step"), any());
    }

    @Test
    void rejectsUnknownProjectBeforeReadingTheFile() {
        UUID other = UUID.randomUUID();
        assertThatThrownBy(() -> service.upload(other, file("a.ifc", ifc)))
                .isInstanceOf(ProjectNotFoundException.class);
        verify(storage, never()).put(anyString(), any(), anyLong(), anyString(), any());
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {
        assertThatThrownBy(() -> service.upload(PROJECT, file("a.ifc", new byte[0])))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("vazio");
        assertThatThrownBy(() -> service.upload(PROJECT, file("a.ifc", new byte[5000])))
                .isInstanceOf(PayloadTooLargeException.class)
                .hasMessageContaining("limite");
        verify(storage, never()).put(anyString(), any(), anyLong(), anyString(), any());
    }

    @Test
    void rejectsContentThatIsNotIfcEvenWithTheRightExtension() {
        assertThatThrownBy(() -> service.upload(PROJECT, file("planta.ifc", "não é IFC".getBytes())))
                .isInstanceOf(InvalidIfcFileException.class);
        verify(storage, never()).put(anyString(), any(), anyLong(), anyString(), any());
    }

    @Test
    void rejectsTruncatedFiles() {
        byte[] truncated = java.util.Arrays.copyOf(ifc, ifc.length - 25);
        assertThatThrownBy(() -> service.upload(PROJECT, file("a.ifc", truncated)))
                .isInstanceOf(InvalidIfcFileException.class)
                .hasMessageContaining("END-ISO-10303-21");
    }

    @Test
    void removesTheStoredFileWhenTheRecordCannotBeSaved() {
        doAnswer(invocation -> {
            ContentStreamProvider provider = invocation.getArgument(1);
            provider.newStream().readAllBytes();
            return null;
        }).when(storage).put(anyString(), any(), anyLong(), anyString(), any());
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("fk"));
        when(projects.existsById(PROJECT)).thenReturn(true, false);

        assertThatThrownBy(() -> service.upload(PROJECT, file("a.ifc", ifc)))
                .isInstanceOf(ProjectNotFoundException.class);
        verify(storage).deleteQuietly(org.mockito.ArgumentMatchers.startsWith("projects/" + PROJECT + "/models/"));
    }

    @Test
    void validatesTheFilename() {
        assertThat(IfcModelService.validateFilename("/tmp/modelo.ifc")).isEqualTo("modelo.ifc");
        assertThatThrownBy(() -> IfcModelService.validateFilename("modelo.pdf"))
                .hasMessageContaining(".ifc");
        assertThatThrownBy(() -> IfcModelService.validateFilename("modelo.ifczip"))
                .hasMessageContaining(".ifczip");
        assertThatThrownBy(() -> IfcModelService.validateFilename(".ifc"))
                .isInstanceOf(InvalidIfcFileException.class);
        assertThatThrownBy(() -> IfcModelService.validateFilename("a".repeat(300) + ".ifc"))
                .hasMessageContaining("255");
        assertThatThrownBy(() -> IfcModelService.validateFilename(null))
                .isInstanceOf(InvalidIfcFileException.class);
    }

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "application/octet-stream", content);
    }
}
