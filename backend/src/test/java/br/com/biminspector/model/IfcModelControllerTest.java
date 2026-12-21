package br.com.biminspector.model;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.biminspector.common.PayloadTooLargeException;
import br.com.biminspector.storage.StorageException;

@WebMvcTest(IfcModelController.class)
class IfcModelControllerTest {

    private static final UUID PROJECT = UUID.fromString("0b6f3f43-9d0a-4f5e-8f2a-3c1d2e4b5a69");
    private static final UUID MODEL = UUID.fromString("5c3a1d7e-2b4f-4e6a-9c8d-1f2e3a4b5c6d");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IfcModelService service;

    private final MockMultipartFile file =
            new MockMultipartFile("file", "aurora.ifc", "application/octet-stream", "ISO-10303-21;".getBytes());

    @Test
    void uploadReturns201WithLocationOfTheModel() throws Exception {
        when(service.upload(eq(PROJECT), any())).thenReturn(new IfcModelResponse(MODEL, PROJECT, "aurora.ifc",
                13, "ab".repeat(32), "IFC4", IfcModelStatus.UPLOADED, Instant.parse("2026-12-21T12:00:00Z")));

        mockMvc.perform(multipart("/api/v1/projects/{id}/models", PROJECT).file(file))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/models/" + MODEL)))
                .andExpect(jsonPath("$.ifcSchema").value("IFC4"))
                .andExpect(jsonPath("$.status").value("UPLOADED"));
    }

    @Test
    void uploadWithoutFileReturns400InPortuguese() throws Exception {
        mockMvc.perform(multipart("/api/v1/projects/{id}/models", PROJECT))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Envie o arquivo no campo file"));
    }

    @Test
    void invalidFileReturns400() throws Exception {
        when(service.upload(eq(PROJECT), any())).thenThrow(new InvalidIfcFileException("Envie um arquivo com extensão .ifc"));

        mockMvc.perform(multipart("/api/v1/projects/{id}/models", PROJECT).file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Envie um arquivo com extensão .ifc"));
    }

    @Test
    void oversizedFileReturns413() throws Exception {
        when(service.upload(eq(PROJECT), any())).thenThrow(new PayloadTooLargeException("limite"));

        mockMvc.perform(multipart("/api/v1/projects/{id}/models", PROJECT).file(file))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.title").value("Arquivo grande demais"));
    }

    @Test
    void storageOutageReturns503WithoutInternalDetails() throws Exception {
        when(service.upload(eq(PROJECT), any()))
                .thenThrow(new StorageException("falha", new RuntimeException("Connection refused: storage:9000")));

        mockMvc.perform(multipart("/api/v1/projects/{id}/models", PROJECT).file(file))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "Não foi possível acessar o armazenamento de arquivos. Tente de novo em instantes."));
    }

    @Test
    void unknownModelReturns404() throws Exception {
        when(service.get(MODEL)).thenThrow(new IfcModelNotFoundException(MODEL));

        mockMvc.perform(get("/api/v1/models/{id}", MODEL))
                .andExpect(status().isNotFound());
    }
}
