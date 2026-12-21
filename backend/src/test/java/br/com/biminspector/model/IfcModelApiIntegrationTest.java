package br.com.biminspector.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import br.com.biminspector.project.ProjectRepository;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/**
 * Upload completo contra PostgreSQL e RustFS reais: migração, criação do bucket, gravação do
 * objeto e limpeza dos arquivos quando o projeto é excluído.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class IfcModelApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Container
    static GenericContainer<?> storage = new GenericContainer<>("rustfs/rustfs:1.1.0")
            .withEnv("RUSTFS_VOLUMES", "/data")
            .withEnv("RUSTFS_ADDRESS", "0.0.0.0:9000")
            .withEnv("RUSTFS_ACCESS_KEY", "biminspector")
            .withEnv("RUSTFS_SECRET_KEY", "biminspector-dev")
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/health").forPort(9000).withStartupTimeout(Duration.ofMinutes(2)));

    @DynamicPropertySource
    static void storageProperties(DynamicPropertyRegistry registry) {
        String url = "http://" + storage.getHost() + ":" + storage.getMappedPort(9000);
        registry.add("bim-inspector.storage.url", () -> url);
        registry.add("bim-inspector.integrations.storage-url", () -> url);
        registry.add("bim-inspector.storage.bucket", () -> "bim-models-it");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProjectRepository projects;

    @Autowired
    private S3Client s3;

    private byte[] ifc;

    @BeforeEach
    void setUp() throws Exception {
        projects.deleteAll();
        try (InputStream in = new ClassPathResource("ifc/minimal-ifc4.ifc").getInputStream()) {
            ifc = in.readAllBytes();
        }
    }

    @Test
    void uploadsStoresAndListsAModel() throws Exception {
        String projectId = createProject("Aurora");

        JsonNode model = json(mockMvc.perform(multipart("/api/v1/projects/{id}/models", projectId)
                        .file(new MockMultipartFile("file", "aurora-arq.ifc", "application/octet-stream", ifc)))
                .andExpect(status().isCreated())
                .andReturn());

        String modelId = model.get("id").asText();
        String sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ifc));
        assertThat(model.get("ifcSchema").asText()).isEqualTo("IFC4");
        assertThat(model.get("sha256").asText()).isEqualTo(sha256);
        assertThat(model.get("sizeBytes").asLong()).isEqualTo(ifc.length);

        // O bucket foi criado na primeira gravação e o objeto tem exatamente o conteúdo enviado.
        String key = "projects/" + projectId + "/models/" + modelId + ".ifc";
        byte[] stored = s3.getObjectAsBytes(request -> request.bucket("bim-models-it").key(key)).asByteArray();
        assertThat(stored).isEqualTo(ifc);

        mockMvc.perform(get("/api/v1/models/{id}", modelId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalFilename").value("aurora-arq.ifc"))
                .andExpect(jsonPath("$.projectId").value(projectId));

        mockMvc.perform(get("/api/v1/projects/{id}/models", projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(modelId));

        // Excluir o projeto remove os registros e os arquivos.
        mockMvc.perform(delete("/api/v1/projects/{id}", projectId)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/models/{id}", modelId)).andExpect(status().isNotFound());
        assertThatThrownBy(() -> s3.headObject(request -> request.bucket("bim-models-it").key(key)))
                .isInstanceOf(NoSuchKeyException.class);
    }

    @Test
    void rejectsFilesThatAreNotIfc() throws Exception {
        String projectId = createProject("Boreal");

        mockMvc.perform(multipart("/api/v1/projects/{id}/models", projectId)
                        .file(new MockMultipartFile("file", "planta.ifc", "application/octet-stream",
                                "%PDF-1.7 não é IFC".getBytes())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "O arquivo não começa com ISO-10303-21; e não é um IFC em formato STEP"));

        mockMvc.perform(multipart("/api/v1/projects/{id}/models", projectId)
                        .file(new MockMultipartFile("file", "planta.pdf", "application/pdf", ifc)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Envie um arquivo com extensão .ifc"));

        mockMvc.perform(get("/api/v1/projects/{id}/models", projectId))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void returns404ForUnknownProject() throws Exception {
        mockMvc.perform(multipart("/api/v1/projects/{id}/models", UUID.randomUUID())
                        .file(new MockMultipartFile("file", "a.ifc", "application/octet-stream", ifc)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/projects/{id}/models", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void openApiDocumentsModelRoutes() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/projects/{projectId}/models'].post").exists())
                .andExpect(jsonPath("$.paths['/api/v1/projects/{projectId}/models'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/models/{id}'].get").exists());
    }

    private String createProject(String name) throws Exception {
        return json(mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asText();
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
