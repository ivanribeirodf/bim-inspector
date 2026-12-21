package br.com.biminspector.model;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Arquivo IFC enviado para um projeto. O conteúdo fica no armazenamento de objetos, na chave
 * {@link #getStorageKey()}; o banco guarda só os metadados.
 */
@Entity
@Table(name = "ifc_models")
public class IfcModel {

    /** Atribuído pela aplicação, porque compõe a chave do objeto antes de o registro existir. */
    @Id
    private UUID id;

    @Column(name = "project_id", nullable = false, updatable = false)
    private UUID projectId;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Column(name = "ifc_schema", nullable = false, length = 30)
    private String ifcSchema;

    @Column(name = "storage_key", nullable = false, length = 500, updatable = false)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private IfcModelStatus status;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    /** null enquanto não persistido: é assim que o Spring Data sabe que o registro é novo. */
    @Version
    private Long version;

    protected IfcModel() {
        // JPA
    }

    public IfcModel(UUID id, UUID projectId, String originalFilename, long sizeBytes, String sha256,
            String ifcSchema, String storageKey) {
        this.id = id;
        this.projectId = projectId;
        this.originalFilename = originalFilename;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.ifcSchema = ifcSchema;
        this.storageKey = storageKey;
        this.status = IfcModelStatus.UPLOADED;
    }

    @PrePersist
    void onCreate() {
        uploadedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public String getIfcSchema() {
        return ifcSchema;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public IfcModelStatus getStatus() {
        return status;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
