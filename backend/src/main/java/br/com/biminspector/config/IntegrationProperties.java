package br.com.biminspector.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Endereços dos serviços externos usados pelo backend.
 */
@ConfigurationProperties(prefix = "bim-inspector.integrations")
public record IntegrationProperties(
        @DefaultValue("http://localhost:9000") String storageUrl,
        @DefaultValue("/health") String storageHealthPath,
        @DefaultValue("http://localhost:8000") String bimEngineUrl,
        @DefaultValue("2s") Duration healthTimeout) {
}
