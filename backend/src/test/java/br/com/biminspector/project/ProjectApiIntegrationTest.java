package br.com.biminspector.project;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Fluxo completo contra um PostgreSQL real: valida as migrações Flyway, o mapeamento JPA
 * (ddl-auto=validate) e o índice único de código.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProjectApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProjectRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void createReadUpdateAndDelete() throws Exception {
        JsonNode created = json(mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "  Edifício Aurora ", "code": "AUR-001", "description": ""}
                                """))
                .andExpect(status().isCreated())
                .andReturn());

        String id = created.get("id").asText();
        assertThat(created.get("name").asText()).isEqualTo("Edifício Aurora");
        assertThat(created.get("description").isNull()).isTrue();
        assertThat(created.get("createdAt").asText()).isNotBlank();

        mockMvc.perform(get("/api/v1/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("AUR-001"));

        mockMvc.perform(put("/api/v1/projects/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Edifício Aurora", "code": "AUR-002", "description": "Torre A"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("AUR-002"))
                .andExpect(jsonPath("$.description").value("Torre A"));

        mockMvc.perform(delete("/api/v1/projects/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsDuplicateCodeIgnoringCase() throws Exception {
        create("Aurora", "AUR-001");
        String otherId = create("Boreal", "BOR-001");

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Outro", "code": "aur-001"}
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/projects/{id}", otherId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Boreal", "code": "AUR-001"}
                                """))
                .andExpect(status().isConflict());

        // Manter o próprio código numa atualização não é conflito.
        mockMvc.perform(put("/api/v1/projects/{id}", otherId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Boreal 2", "code": "BOR-001"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void listsWithSearchSortAndPagination() throws Exception {
        create("Charlie", "C-1");
        create("alfa", null);
        create("Bravo", "AUR-9");

        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].name").value("Bravo"))
                .andExpect(jsonPath("$.content[2].name").value("alfa"));

        mockMvc.perform(get("/api/v1/projects").param("sort", "createdAt,desc").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Bravo"))
                .andExpect(jsonPath("$.totalPages").value(2));

        // A busca olha o nome e o código, sem diferenciar maiúsculas.
        mockMvc.perform(get("/api/v1/projects").param("search", "aur"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Bravo"));

        mockMvc.perform(get("/api/v1/projects").param("search", "ALF"))
                .andExpect(jsonPath("$.content[0].name").value("alfa"));
    }

    @Test
    void openApiDocumentsProjectRoutes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/projects'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/projects'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/projects/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/projects/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/v1/projects/{id}'].delete").exists())
                .andExpect(jsonPath("$.paths['/api/v1/projects'].get.parameters[*].name", hasItem("search")))
                .andExpect(jsonPath("$.paths['/api/v1/projects'].get.parameters[*].name", hasItem("page")));
    }

    private String create(String name, String code) throws Exception {
        String body = objectMapper.writeValueAsString(new ProjectRequest(name, code, null));
        return json(mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
