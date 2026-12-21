package br.com.biminspector.analysis;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

public record AnalysisResponse(
        UUID id,
        UUID modelId,
        ValidationRunStatus status,
        Instant requestedAt,
        Instant startedAt,
        Instant finishedAt,
        @Schema(description = "Versão do BIM Engine que executou a análise", example = "0.2.0")
        String engineVersion,
        @Schema(description = "Versão do IfcOpenShell usada", example = "0.9.0.post1")
        String ifcopenshellVersion,
        @Schema(description = "Duração do processamento em milissegundos")
        Long durationMs,
        @Schema(description = "Código do erro quando status = FAILED", example = "INVALID_IFC")
        String errorCode,
        String errorMessage,
        @Schema(description = "Metadados extraídos quando status = SUCCEEDED")
        ModelMetadata metadata) {

    static AnalysisResponse from(ValidationRun run) {
        return new AnalysisResponse(
                run.getId(),
                run.getModelId(),
                run.getStatus(),
                run.getRequestedAt(),
                run.getStartedAt(),
                run.getFinishedAt(),
                run.getEngineVersion(),
                run.getIfcopenshellVersion(),
                run.getDurationMs(),
                run.getErrorCode(),
                run.getErrorMessage(),
                run.getMetadata());
    }
}
