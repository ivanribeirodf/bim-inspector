package br.com.biminspector.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Acesso ao armazenamento de objetos compatível com S3 (RustFS no ambiente local).
 */
@ConfigurationProperties(prefix = "bim-inspector.storage")
public record StorageProperties(
        @DefaultValue("http://localhost:9000") String url,
        @DefaultValue("biminspector") String accessKey,
        @DefaultValue("biminspector-dev") String secretKey,
        @DefaultValue("bim-models") String bucket,
        @DefaultValue("us-east-1") String region) {
}
