package br.com.biminspector.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

import br.com.biminspector.model.IfcModel;
import br.com.biminspector.model.IfcModelRepository;
import br.com.biminspector.project.Project;
import br.com.biminspector.project.ProjectRepository;

/**
 * Fluxo da análise contra PostgreSQL real e um BIM Engine simulado (servidor HTTP local). O BIM
 * Engine real, com IfcOpenShell, é exercitado nos testes dele e no job do Docker Compose da CI.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AnalysisApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    static final FakeEngine engine = FakeEngine.start();

    @DynamicPropertySource
    static void engineProperties(DynamicPropertyRegistry registry) {
        registry.add("bim-inspector.integrations.bim-engine-url", engine::url);
    }

    @AfterAll
    static void stopEngine() {
        engine.server.stop(0);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProjectRepository projects;

    @Autowired
    private IfcModelRepository models;

    @Autowired
    private ValidationRunRepository runs;

    @Autowired
    private AnalysisService service;

    private IfcModel model;

    @BeforeEach
    void setUp() {
        projects.deleteAll();
        engine.requests.clear();
        engine.respond(200, SUCCESS);
        Project project = projects.saveAndFlush(new Project("Aurora", null, null));
        UUID modelId = UUID.randomUUID();
        model = models.saveAndFlush(new IfcModel(modelId, project.getId(), "aurora.ifc", 1234, "ab".repeat(32),
                "IFC4", "projects/" + project.getId() + "/models/" + modelId + ".ifc"));
    }

    @Test
    void analysesTheModelAndKeepsTheResult() throws Exception {
        var response = mockMvc.perform(post("/api/v1/models/{id}/analyses", model.getId()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.modelId").value(model.getId().toString()))
                .andReturn().getResponse();
        String runId = json(response.getContentAsString()).get("id").asText();
        assertThat(response.getHeader("Location")).endsWith("/api/v1/analyses/" + runId);

        JsonNode done = awaitFinished(runId);

        assertThat(done.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(done.get("engineVersion").asText()).isEqualTo("0.2.0");
        assertThat(done.get("ifcopenshellVersion").asText()).isEqualTo("0.9.0.post1");
        assertThat(done.get("startedAt").isNull()).isFalse();
        assertThat(done.get("finishedAt").isNull()).isFalse();
        assertThat(done.get("durationMs").asLong()).isGreaterThanOrEqualTo(0);
        JsonNode metadata = done.get("metadata");
        assertThat(metadata.get("schema").asText()).isEqualTo("IFC4");
        assertThat(metadata.get("header").get("originatingSystem").asText()).isEqualTo("Ferramenta 2026");
        assertThat(metadata.get("applications").get(0).get("developer").asText()).isEqualTo("Fornecedor");
        assertThat(metadata.get("authors").get(0).get("person").asText()).isEqualTo("Ana Souza");
        assertThat(metadata.get("totalProducts").asLong()).isEqualTo(6);
        // Ordem por contagem, mantida depois de passar pelo JSONB.
        assertThat(metadata.get("productCounts").get(0).get("type").asText()).isEqualTo("IfcWall");
        assertThat(metadata.get("productCounts").get(1).get("type").asText()).isEqualTo("IfcBuildingStorey");
        assertThat(metadata.get("productCounts").get(2).get("type").asText()).isEqualTo("IfcDoor");

        // O backend mandou a chave do objeto e o SHA-256 registrado no upload.
        JsonNode sent = objectMapper.readTree(engine.requests.get(0));
        assertThat(sent.get("storage_key").asText()).isEqualTo(model.getStorageKey());
        assertThat(sent.get("sha256").asText()).isEqualTo(model.getSha256());

        mockMvc.perform(get("/api/v1/models/{id}/analyses", model.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(runId));
    }

    @Test
    void recordsTheEngineErrorWhenTheFileIsInvalid() throws Exception {
        engine.respond(422, """
                {"code":"INVALID_IFC","message":"O IfcOpenShell não conseguiu abrir o arquivo","engine_version":"0.2.0"}
                """);

        String runId = requestAnalysis();
        JsonNode done = awaitFinished(runId);

        assertThat(done.get("status").asText()).isEqualTo("FAILED");
        assertThat(done.get("errorCode").asText()).isEqualTo("INVALID_IFC");
        assertThat(done.get("errorMessage").asText()).isEqualTo("O IfcOpenShell não conseguiu abrir o arquivo");
        assertThat(done.get("engineVersion").asText()).isEqualTo("0.2.0");
        assertThat(done.get("metadata").isNull()).isTrue();
    }

    @Test
    void recordsUnexpectedEngineResponses() throws Exception {
        engine.respond(502, "<html>Bad Gateway</html>");

        JsonNode done = awaitFinished(requestAnalysis());

        assertThat(done.get("status").asText()).isEqualTo("FAILED");
        assertThat(done.get("errorCode").asText()).isEqualTo("ENGINE_ERROR");
        assertThat(done.get("errorMessage").asText()).contains("HTTP 502");
    }

    @Test
    void secondRequestWhileRunningReturnsTheSameAnalysis() throws Exception {
        CountDownLatch release = engine.block();
        try {
            String first = requestAnalysis();
            await().atMost(Duration.ofSeconds(10))
                    .until(() -> runs.findById(UUID.fromString(first)).orElseThrow().getStatus()
                            == ValidationRunStatus.RUNNING);

            String second = requestAnalysis();

            assertThat(second).isEqualTo(first);
        } finally {
            release.countDown();
        }
    }

    @Test
    void openRunsAreMarkedAsInterruptedOnStartup() {
        ValidationRun stuck = runs.saveAndFlush(new ValidationRun(model.getId()));

        service.failInterruptedRuns();

        ValidationRun after = runs.findById(stuck.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo(ValidationRunStatus.FAILED);
        assertThat(after.getErrorCode()).isEqualTo("INTERRUPTED");
        assertThat(after.getFinishedAt()).isNotNull();
    }

    @Test
    void unknownModelOrAnalysisReturns404() throws Exception {
        mockMvc.perform(post("/api/v1/models/{id}/analyses", UUID.randomUUID()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/analyses/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Recurso não encontrado"));
    }

    @Test
    void analysesAreDeletedWithTheProject() throws Exception {
        String runId = requestAnalysis();
        awaitFinished(runId);

        projects.deleteAll();

        assertThat(runs.findById(UUID.fromString(runId))).isEmpty();
    }

    private String requestAnalysis() throws Exception {
        return json(mockMvc.perform(post("/api/v1/models/{id}/analyses", model.getId()))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
    }

    private JsonNode awaitFinished(String runId) {
        return await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(100)).until(
                () -> json(mockMvc.perform(get("/api/v1/analyses/{id}", runId))
                        .andExpect(status().isOk())
                        .andReturn().getResponse().getContentAsString()),
                body -> !List.of("PENDING", "RUNNING").contains(body.get("status").asText()));
    }

    private JsonNode json(String body) throws IOException {
        return objectMapper.readTree(body);
    }

    private static final String SUCCESS = """
            {
              "engine_version": "0.2.0",
              "ifcopenshell_version": "0.9.0.post1",
              "started_at": "2026-12-21T12:00:00Z",
              "finished_at": "2026-12-21T12:00:01Z",
              "duration_ms": 850,
              "file_size_bytes": 1234,
              "metadata": {
                "schema": "IFC4",
                "schema_identifier": "IFC4",
                "header": {
                  "name": "aurora.ifc", "time_stamp": "2026-12-21T12:00:00", "authors": ["Ana Souza"],
                  "organizations": ["Escritório"], "preprocessor_version": "IfcOpenShell",
                  "originating_system": "Ferramenta 2026", "authorization": null, "description": []
                },
                "applications": [{"name": "Ferramenta", "version": "2026.1", "identifier": "F", "developer": "Fornecedor"}],
                "authors": [{"person": "Ana Souza", "organization": "Escritório"}],
                "project": {"global_id": "0YvctVUKr0kugbFTf53O9L", "name": "Aurora", "long_name": null,
                            "description": null, "phase": null},
                "total_entities": 40,
                "total_products": 6,
                "product_counts": {"IfcDoor": 1, "IfcWall": 3, "IfcBuildingStorey": 2},
                "entity_counts": {"IfcWall": 3, "IfcPerson": 1},
                "campo_novo": "ignorado"
              }
            }
            """;

    /** BIM Engine simulado: responde o que o teste configurar e guarda os corpos recebidos. */
    static final class FakeEngine {

        final HttpServer server;
        final List<String> requests = new CopyOnWriteArrayList<>();
        private volatile int status;
        private volatile String body;
        private volatile CountDownLatch gate;

        private FakeEngine(HttpServer server) {
            this.server = server;
        }

        static FakeEngine start() {
            try {
                HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                FakeEngine engine = new FakeEngine(server);
                server.createContext("/v1/inspections", exchange -> {
                    engine.requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    CountDownLatch latch = engine.gate;
                    if (latch != null) {
                        try {
                            latch.await(30, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    byte[] bytes = engine.body.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(engine.status, bytes.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(bytes);
                    }
                });
                server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
                server.start();
                return engine;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort();
        }

        void respond(int status, String body) {
            this.gate = null;
            this.status = status;
            this.body = body;
        }

        CountDownLatch block() {
            CountDownLatch latch = new CountDownLatch(1);
            this.gate = latch;
            return latch;
        }
    }
}
