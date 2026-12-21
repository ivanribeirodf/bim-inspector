package br.com.biminspector.analysis;

import java.net.URI;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import br.com.biminspector.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Análises", description = "Análise de modelos IFC pelo BIM Engine")
public class AnalysisController {

    private final AnalysisService service;

    public AnalysisController(AnalysisService service) {
        this.service = service;
    }

    @PostMapping("/models/{modelId}/analyses")
    @Operation(summary = "Solicitar análise",
            description = "Registra a análise e devolve na hora, com status PENDING. O BIM Engine abre o modelo "
                    + "com o IfcOpenShell em segundo plano; consulte o resultado em GET /api/v1/analyses/{id}. "
                    + "Se já houver uma análise em andamento para o modelo, devolve essa.")
    @ApiResponse(responseCode = "202", description = "Análise registrada ou já em andamento")
    @ApiResponse(responseCode = "404", description = "Modelo não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Fila de análises cheia",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<AnalysisResponse> request(@PathVariable UUID modelId) {
        AnalysisResponse run = service.request(modelId);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/analyses/{id}")
                .buildAndExpand(run.id())
                .toUri();
        return ResponseEntity.accepted().location(location).body(run);
    }

    @GetMapping("/models/{modelId}/analyses")
    @Operation(summary = "Listar análises do modelo", description = "Da mais recente para a mais antiga.")
    @ApiResponse(responseCode = "200", description = "Página de análises")
    @ApiResponse(responseCode = "404", description = "Modelo não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public PageResponse<AnalysisResponse> list(
            @PathVariable UUID modelId,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.from(service.list(modelId, pageable));
    }

    @GetMapping("/analyses/{id}")
    @Operation(summary = "Consultar resultado da análise")
    @ApiResponse(responseCode = "200", description = "Análise encontrada")
    @ApiResponse(responseCode = "404", description = "Análise não encontrada",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public AnalysisResponse get(@PathVariable UUID id) {
        return service.get(id);
    }
}
