package br.com.biminspector.model;

import java.net.URI;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import br.com.biminspector.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Modelos IFC", description = "Upload e consulta de modelos IFC")
public class IfcModelController {

    private final IfcModelService service;

    public IfcModelController(IfcModelService service) {
        this.service = service;
    }

    @PostMapping(path = "/projects/{projectId}/models", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Enviar modelo IFC",
            description = "Recebe um arquivo .ifc (STEP, ISO 10303-21) no campo file. O conteúdo é conferido "
                    + "pelo cabeçalho, não só pela extensão.")
    @ApiResponse(responseCode = "201", description = "Modelo recebido e armazenado")
    @ApiResponse(responseCode = "400", description = "Arquivo ausente, vazio, com extensão errada ou que não é IFC",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Projeto não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "413", description = "Arquivo acima do limite de tamanho",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "Armazenamento de objetos indisponível",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<IfcModelResponse> upload(
            @PathVariable UUID projectId,
            @Parameter(description = "Arquivo .ifc") @RequestPart("file") MultipartFile file) {
        IfcModelResponse created = service.upload(projectId, file);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/models/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/projects/{projectId}/models")
    @Operation(summary = "Listar modelos do projeto", description = "Lista paginada, do envio mais recente ao mais antigo.")
    @ApiResponse(responseCode = "200", description = "Página de modelos")
    @ApiResponse(responseCode = "404", description = "Projeto não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public PageResponse<IfcModelResponse> list(
            @PathVariable UUID projectId,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.from(service.list(projectId, pageable));
    }

    @GetMapping("/models/{id}")
    @Operation(summary = "Consultar modelo")
    @ApiResponse(responseCode = "200", description = "Modelo encontrado")
    @ApiResponse(responseCode = "404", description = "Modelo não encontrado",
            content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    public IfcModelResponse get(@PathVariable UUID id) {
        return service.get(id);
    }
}
