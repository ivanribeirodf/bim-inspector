package br.com.biminspector.analysis;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Resposta do BIM Engine em POST /v1/inspections, lida com nomes em snake_case. */
@JsonIgnoreProperties(ignoreUnknown = true)
record EngineInspection(
        String engineVersion,
        String ifcopenshellVersion,
        long durationMs,
        long fileSizeBytes,
        Metadata metadata) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Metadata(
            String schema,
            String schemaIdentifier,
            ModelMetadata.Header header,
            List<ModelMetadata.Application> applications,
            List<ModelMetadata.Author> authors,
            ModelMetadata.Project project,
            long totalEntities,
            long totalProducts,
            Map<String, Long> productCounts,
            Map<String, Long> entityCounts) {

        ModelMetadata toModelMetadata() {
            return new ModelMetadata(schema, schemaIdentifier, header, nullToEmpty(applications),
                    nullToEmpty(authors), project, totalEntities, totalProducts, sorted(productCounts),
                    sorted(entityCounts));
        }

        private static <T> List<T> nullToEmpty(List<T> list) {
            return list == null ? List.of() : list;
        }

        private static List<ModelMetadata.EntityCount> sorted(Map<String, Long> counts) {
            if (counts == null) {
                return List.of();
            }
            return counts.entrySet().stream()
                    .map(entry -> new ModelMetadata.EntityCount(entry.getKey(), entry.getValue()))
                    .sorted(Comparator.comparingLong(ModelMetadata.EntityCount::count).reversed()
                            .thenComparing(ModelMetadata.EntityCount::type))
                    .toList();
        }
    }
}
