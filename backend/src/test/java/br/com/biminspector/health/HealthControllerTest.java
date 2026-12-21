package br.com.biminspector.health;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(HealthController.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @Test
    void returns200WhenAllComponentsAreUp() throws Exception {
        when(healthService.check()).thenReturn(response(HealthResponse.Status.UP, ComponentHealth.up()));

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.database.status").value("UP"))
                .andExpect(jsonPath("$.components.database.up").doesNotExist());
    }

    @Test
    void returns503WhenAComponentIsDown() throws Exception {
        when(healthService.check()).thenReturn(
                response(HealthResponse.Status.DEGRADED, ComponentHealth.down("ConnectException")));

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.components.database.details").value("ConnectException"));
    }

    private static HealthResponse response(HealthResponse.Status status, ComponentHealth database) {
        return new HealthResponse(status, "backend", "test", Instant.now(),
                Map.of("database", database));
    }
}
