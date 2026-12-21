package br.com.biminspector.analysis;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Metadados extraídos do modelo pelo BIM Engine (IfcOpenShell). Guardados em JSON na execução
 * da análise. As contagens são listas, e não mapas, para manter a ordem (mais frequente primeiro).
 */
public record ModelMetadata(
        @Schema(description = "Esquema IFC lido pelo IfcOpenShell", example = "IFC4")
        String schema,
        @Schema(description = "Identificador completo do esquema", example = "IFC4X3_ADD2")
        String schemaIdentifier,
        Header header,
        @Schema(description = "Aplicações de origem (IfcApplication)")
        List<Application> applications,
        @Schema(description = "Usuários donos dos objetos (IfcOwnerHistory.OwningUser)")
        List<Author> authors,
        Project project,
        @Schema(description = "Total de instâncias no arquivo")
        long totalEntities,
        @Schema(description = "Total de elementos físicos e espaciais (subtipos de IfcProduct)")
        long totalProducts,
        @Schema(description = "Subtipos de IfcProduct por classe, do mais frequente ao menos")
        List<EntityCount> productCounts,
        @Schema(description = "Todas as instâncias por classe exata, do mais frequente ao menos")
        List<EntityCount> entityCounts) {

    /** Cabeçalho STEP (FILE_NAME e FILE_DESCRIPTION). */
    public record Header(
            String name,
            String timeStamp,
            List<String> authors,
            List<String> organizations,
            String preprocessorVersion,
            String originatingSystem,
            String authorization,
            List<String> description) {
    }

    public record Application(String name, String version, String identifier, String developer) {
    }

    public record Author(String person, String organization) {
    }

    public record Project(String globalId, String name, String longName, String description, String phase) {
    }

    public record EntityCount(@Schema(example = "IfcWall") String type, long count) {
    }
}
