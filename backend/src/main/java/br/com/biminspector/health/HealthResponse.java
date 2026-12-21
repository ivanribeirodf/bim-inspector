package br.com.biminspector.health;

import java.time.Instant;
import java.util.Map;

public record HealthResponse(
        Status status,
        String service,
        String version,
        Instant timestamp,
        Map<String, ComponentHealth> components) {

    public enum Status { UP, DEGRADED }
}
