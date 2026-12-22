package br.com.biminspector.analysis;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;

/**
 * Chama o BIM Engine para abrir o modelo no armazenamento e extrair os metadados. O BIM Engine
 * lê o arquivo direto do bucket; o backend só manda a chave e o SHA-256 registrado no upload.
 */
@Component
class BimEngineClient {

    static final String ENGINE_UNAVAILABLE = "ENGINE_UNAVAILABLE";
    static final String ENGINE_ERROR = "ENGINE_ERROR";

    private final RestClient restClient;
    private final ObjectMapper snakeCase;

    BimEngineClient(@Qualifier("bimEngineRestClient") RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.snakeCase = objectMapper.copy()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    EngineInspection inspect(String storageKey, String sha256) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("storage_key", storageKey);
        body.put("sha256", sha256);
        try {
            return restClient.post()
                    .uri("/v1/inspections")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .exchange((request, response) -> {
                        byte[] content = response.getBody().readAllBytes();
                        if (response.getStatusCode().is2xxSuccessful()) {
                            return snakeCase.readValue(content, EngineInspection.class);
                        }
                        throw toException(response.getStatusCode().value(), content);
                    });
        } catch (ResourceAccessException e) {
            throw new BimEngineException(ENGINE_UNAVAILABLE,
                    "O BIM Engine não respondeu: " + rootMessage(e), null, e);
        }
    }

    private BimEngineException toException(int status, byte[] content) {
        try {
            EngineError error = snakeCase.readValue(content, EngineError.class);
            if (error.code() != null && error.message() != null) {
                return new BimEngineException(error.code(), error.message(), error.engineVersion(), null);
            }
        } catch (IOException ignored) {
            // Corpo fora do formato do BIM Engine (por exemplo, erro de um proxy).
        }
        return new BimEngineException(ENGINE_ERROR, "O BIM Engine respondeu HTTP " + status, null, null);
    }

    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() != null ? root.getMessage() : root.getClass().getSimpleName();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EngineError(String code, String message, String engineVersion) {
    }
}
