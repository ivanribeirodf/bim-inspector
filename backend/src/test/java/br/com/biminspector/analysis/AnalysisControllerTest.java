package br.com.biminspector.analysis;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.biminspector.common.ServiceUnavailableException;
import br.com.biminspector.model.IfcModelNotFoundException;

@WebMvcTest(AnalysisController.class)
class AnalysisControllerTest {

    private static final UUID MODEL = UUID.fromString("5c3a1d7e-2b4f-4e6a-9c8d-1f2e3a4b5c6d");
    private static final UUID RUN = UUID.fromString("7d1e2f3a-4b5c-4d6e-8f9a-0b1c2d3e4f5a");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalysisService service;

    private static AnalysisResponse pending() {
        return new AnalysisResponse(RUN, MODEL, ValidationRunStatus.PENDING, Instant.parse("2026-12-21T12:00:00Z"),
                null, null, null, null, null, null, null, null);
    }

    @Test
    void requestReturns202WithLocationOfTheAnalysis() throws Exception {
        when(service.request(MODEL)).thenReturn(pending());

        mockMvc.perform(post("/api/v1/models/{id}/analyses", MODEL))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", endsWith("/api/v1/analyses/" + RUN)))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void requestForUnknownModelReturns404() throws Exception {
        when(service.request(MODEL)).thenThrow(new IfcModelNotFoundException(MODEL));

        mockMvc.perform(post("/api/v1/models/{id}/analyses", MODEL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Modelo " + MODEL + " não encontrado"));
    }

    @Test
    void fullQueueReturns503() throws Exception {
        when(service.request(MODEL)).thenThrow(new ServiceUnavailableException("Há análises demais na fila."));

        mockMvc.perform(post("/api/v1/models/{id}/analyses", MODEL))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Há análises demais na fila."));
    }

    @Test
    void getReturnsTheAnalysis() throws Exception {
        when(service.get(RUN)).thenReturn(pending());

        mockMvc.perform(get("/api/v1/analyses/{id}", RUN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelId").value(MODEL.toString()));
    }

    @Test
    void invalidIdReturns400() throws Exception {
        mockMvc.perform(get("/api/v1/analyses/{id}", "abc"))
                .andExpect(status().isBadRequest());
    }
}
