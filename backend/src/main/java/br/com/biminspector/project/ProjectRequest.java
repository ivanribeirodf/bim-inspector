package br.com.biminspector.project;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Dados para criar ou atualizar um projeto. O PUT substitui todos os campos.
 */
public record ProjectRequest(
        @Schema(description = "Nome do projeto", example = "Edifício Residencial Aurora", maxLength = 150)
        @NotBlank(message = "O nome é obrigatório")
        @Size(max = 150, message = "O nome deve ter no máximo 150 caracteres")
        String name,

        @Schema(description = "Código interno, único quando informado", example = "AUR-001", maxLength = 50,
                nullable = true)
        @Size(max = 50, message = "O código deve ter no máximo 50 caracteres")
        @Pattern(regexp = "^\\s*$|^\\s*[A-Za-z0-9][A-Za-z0-9._/-]*\\s*$",
                message = "O código aceita letras, números, ponto, hífen, barra e sublinhado")
        String code,

        @Schema(description = "Descrição livre", maxLength = 2000, nullable = true)
        @Size(max = 2000, message = "A descrição deve ter no máximo 2000 caracteres")
        String description) {

    /** Remove espaços nas pontas e troca textos vazios por null. */
    ProjectRequest normalized() {
        return new ProjectRequest(trimToNull(name), trimToNull(code), trimToNull(description));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
