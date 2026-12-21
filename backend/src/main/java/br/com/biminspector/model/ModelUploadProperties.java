package br.com.biminspector.model;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Limites do upload de modelos. O limite de tamanho do multipart (spring.servlet.multipart)
 * usa o mesmo valor e barra antes os pedidos muito maiores.
 */
@ConfigurationProperties(prefix = "bim-inspector.models")
public record ModelUploadProperties(
        @DefaultValue("500MB") DataSize maxFileSize,
        @DefaultValue("64KB") DataSize maxHeaderSize) {
}
