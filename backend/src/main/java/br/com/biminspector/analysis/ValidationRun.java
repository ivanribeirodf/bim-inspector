package br.com.biminspector.analysis;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Uma execução de análise de um modelo IFC. Registra quando foi pedida, quando rodou, com qual
 * versão do BIM Engine e do IfcOpenShell, e o resultado ou o erro.
 */
@Entity
@Table(name = "validation_runs")
public class ValidationRun {

    static final int MAX_ERROR_LENGTH = 2000;

    @Id
    private UUID id;

    @Column(name = "model_id", nullable = false, updatable = false)
    private UUID modelId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ValidationRunStatus status;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "engine_version", length = 50)
    private String engineVersion;

    @Column(name = "ifcopenshell_version", length = 50)
    private String ifcopenshellVersion;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "error_code", length = 50)
    private String errorCode;

    @Column(name = "error_message", length = MAX_ERROR_LENGTH)
    private String errorMessage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private ModelMetadata metadata;

    /** null enquanto não persistido: é assim que o Spring Data sabe que o registro é novo. */
    @Version
    private Long version;

    protected ValidationRun() {
        // JPA
    }

    public ValidationRun(UUID modelId) {
        this.id = UUID.randomUUID();
        this.modelId = modelId;
        this.status = ValidationRunStatus.PENDING;
        this.requestedAt = now();
    }

    void start() {
        status = ValidationRunStatus.RUNNING;
        startedAt = now();
    }

    void succeed(String engineVersion, String ifcopenshellVersion, ModelMetadata metadata) {
        finish(ValidationRunStatus.SUCCEEDED, engineVersion);
        this.ifcopenshellVersion = truncate(ifcopenshellVersion, 50);
        this.metadata = metadata;
    }

    void fail(String errorCode, String errorMessage, String engineVersion) {
        finish(ValidationRunStatus.FAILED, engineVersion);
        this.errorCode = truncate(errorCode, 50);
        this.errorMessage = truncate(errorMessage, MAX_ERROR_LENGTH);
    }

    private void finish(ValidationRunStatus status, String engineVersion) {
        this.status = status;
        this.finishedAt = now();
        this.engineVersion = truncate(engineVersion, 50);
        if (startedAt != null) {
            this.durationMs = Duration.between(startedAt, finishedAt).toMillis();
        }
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    public UUID getId() {
        return id;
    }

    public UUID getModelId() {
        return modelId;
    }

    public ValidationRunStatus getStatus() {
        return status;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public String getEngineVersion() {
        return engineVersion;
    }

    public String getIfcopenshellVersion() {
        return ifcopenshellVersion;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public ModelMetadata getMetadata() {
        return metadata;
    }
}
