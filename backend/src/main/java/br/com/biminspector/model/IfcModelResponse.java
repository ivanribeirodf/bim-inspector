package br.com.biminspector.model;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

public record IfcModelResponse(
        UUID id,
        UUID projectId,
        @Schema(description = "Nome do arquivo como foi enviado", example = "aurora-arquitetura.ifc")
        String originalFilename,
        @Schema(description = "Tamanho em bytes", example = "1048576")
        long sizeBytes,
        @Schema(description = "SHA-256 do conteúdo, em hexadecimal")
        String sha256,
        @Schema(description = "Esquema declarado em FILE_SCHEMA no cabeçalho", example = "IFC4")
        String ifcSchema,
        IfcModelStatus status,
        Instant uploadedAt) {

    static IfcModelResponse from(IfcModel model) {
        return new IfcModelResponse(
                model.getId(),
                model.getProjectId(),
                model.getOriginalFilename(),
                model.getSizeBytes(),
                model.getSha256(),
                model.getIfcSchema(),
                model.getStatus(),
                model.getUploadedAt());
    }
}
