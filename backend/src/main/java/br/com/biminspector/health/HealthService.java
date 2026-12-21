package br.com.biminspector.health;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import br.com.biminspector.config.IntegrationProperties;

/**
 * Verifica a disponibilidade do banco, do armazenamento de objetos (S3) e do BIM Engine.
 */
@Service
public class HealthService {

    private final JdbcTemplate jdbcTemplate;
    private final RestClient restClient;
    private final IntegrationProperties integrations;
    private final String version;

    public HealthService(JdbcTemplate jdbcTemplate,
                         @Qualifier("healthRestClient") RestClient restClient,
                         IntegrationProperties integrations,
                         @Value("${bim-inspector.version:dev}") String version) {
        this.jdbcTemplate = jdbcTemplate;
        this.restClient = restClient;
        this.integrations = integrations;
        this.version = version;
    }

    public HealthResponse check() {
        Map<String, ComponentHealth> components = new LinkedHashMap<>();
        components.put("database", checkDatabase());
        components.put("storage", checkHttp(integrations.storageUrl() + integrations.storageHealthPath()));
        components.put("bimEngine", checkHttp(integrations.bimEngineUrl() + "/health"));

        boolean allUp = components.values().stream().allMatch(ComponentHealth::isUp);
        return new HealthResponse(
                allUp ? HealthResponse.Status.UP : HealthResponse.Status.DEGRADED,
                "backend",
                version,
                Instant.now(),
                components);
    }

    private ComponentHealth checkDatabase() {
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return ComponentHealth.up();
        } catch (RuntimeException e) {
            return ComponentHealth.down(e.getClass().getSimpleName());
        }
    }

    private ComponentHealth checkHttp(String url) {
        try {
            restClient.get().uri(url).retrieve().toBodilessEntity();
            return ComponentHealth.up();
        } catch (RuntimeException e) {
            return ComponentHealth.down(e.getClass().getSimpleName());
        }
    }
}
