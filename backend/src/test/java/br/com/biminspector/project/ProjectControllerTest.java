package br.com.biminspector.project;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProjectController.class)
class ProjectControllerTest {

    private static final UUID ID = UUID.fromString("0b6f3f43-9d0a-4f5e-8f2a-3c1d2e4b5a69");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService service;

    @Test
    void createReturns201WithLocation() throws Exception {
        when(service.create(any())).thenReturn(project("Aurora", "AUR-001"));

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Aurora", "code": "AUR-001", "description": null}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/projects/" + ID)))
                .andExpect(jsonPath("$.id").value(ID.toString()))
                .andExpect(jsonPath("$.name").value("Aurora"));
    }

    @Test
    void createRejectsInvalidFieldsWithProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "  ", "code": "com espaço"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.name").value("O nome é obrigatório"))
                .andExpect(jsonPath("$.errors.code").exists());

        verify(service, never()).create(any());
    }

    @Test
    void createRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createReturns409WhenCodeIsTaken() throws Exception {
        when(service.create(any())).thenThrow(new DuplicateProjectCodeException("AUR-001"));

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Aurora", "code": "AUR-001"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Já existe um projeto com o código AUR-001"));
    }

    @Test
    void getReturns404WhenMissing() throws Exception {
        when(service.get(ID)).thenThrow(new ProjectNotFoundException(ID));

        mockMvc.perform(get("/api/v1/projects/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso não encontrado"));
    }

    @Test
    void getReturns400ForInvalidId() throws Exception {
        mockMvc.perform(get("/api/v1/projects/{id}", "nao-e-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Valor inválido para o parâmetro id"));
    }

    @Test
    void listReturnsPageAndPassesFilters() throws Exception {
        when(service.list(eq("aur"), any(Pageable.class))).thenReturn(
                new PageImpl<>(List.of(project("Aurora", "AUR-001")), PageRequest.of(1, 5), 6));

        mockMvc.perform(get("/api/v1/projects").param("search", "aur").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Aurora"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(6))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void listRejectsUnknownSortField() throws Exception {
        mockMvc.perform(get("/api/v1/projects").param("sort", "version,desc"))
                .andExpect(status().isBadRequest());

        verify(service, never()).list(any(), any());
    }

    @Test
    void updateReturnsUpdatedProject() throws Exception {
        when(service.update(eq(ID), any())).thenReturn(project("Aurora II", null));

        mockMvc.perform(put("/api/v1/projects/{id}", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Aurora II"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Aurora II"));
    }

    @Test
    void deleteReturns204() throws Exception {
        mockMvc.perform(delete("/api/v1/projects/{id}", ID))
                .andExpect(status().isNoContent());

        verify(service).delete(ID);
    }

    @Test
    void deleteReturns404WhenMissing() throws Exception {
        doThrow(new ProjectNotFoundException(ID)).when(service).delete(ID);

        mockMvc.perform(delete("/api/v1/projects/{id}", ID))
                .andExpect(status().isNotFound());
    }

    private static ProjectResponse project(String name, String code) {
        Instant now = Instant.parse("2026-12-21T12:00:00Z");
        return new ProjectResponse(ID, name, code, null, now, now);
    }
}
