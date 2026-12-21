package br.com.biminspector.project;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(
        UUID id,
        String name,
        String code,
        String description,
        Instant createdAt,
        Instant updatedAt) {

    static ProjectResponse from(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getCode(),
                project.getDescription(),
                project.getCreatedAt(),
                project.getUpdatedAt());
    }
}
