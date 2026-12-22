package br.com.biminspector.analysis;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.biminspector.common.ServiceUnavailableException;
import br.com.biminspector.model.IfcModel;
import br.com.biminspector.model.IfcModelNotFoundException;
import br.com.biminspector.model.IfcModelRepository;

/**
 * Pede ao BIM Engine a análise de um modelo e registra cada execução (ValidationRun). O pedido
 * responde na hora com a execução PENDING; o processamento segue em segundo plano, e o cliente
 * consulta o resultado em GET /api/v1/analyses/{id}.
 */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
    private static final Set<ValidationRunStatus> OPEN =
            EnumSet.of(ValidationRunStatus.PENDING, ValidationRunStatus.RUNNING);
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("requestedAt"), Sort.Order.asc("id"));

    static final String INTERRUPTED = "INTERRUPTED";
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private final ValidationRunRepository runs;
    private final IfcModelRepository models;
    private final BimEngineClient engine;
    private final TaskExecutor executor;

    public AnalysisService(ValidationRunRepository runs, IfcModelRepository models, BimEngineClient engine,
            @Qualifier("analysisExecutor") TaskExecutor executor) {
        this.runs = runs;
        this.models = models;
        this.engine = engine;
        this.executor = executor;
    }

    /**
     * Registra uma análise do modelo e agenda o processamento. Se já houver uma em andamento
     * para o mesmo modelo, devolve essa em vez de criar outra.
     */
    public AnalysisResponse request(UUID modelId) {
        if (!models.existsById(modelId)) {
            throw new IfcModelNotFoundException(modelId);
        }
        var open = runs.findFirstByModelIdAndStatusIn(modelId, OPEN);
        if (open.isPresent()) {
            return AnalysisResponse.from(open.get());
        }
        ValidationRun run;
        try {
            run = runs.saveAndFlush(new ValidationRun(modelId));
        } catch (DataIntegrityViolationException e) {
            // Outro pedido abriu uma análise ao mesmo tempo (índice único) ou o modelo foi excluído.
            return runs.findFirstByModelIdAndStatusIn(modelId, OPEN)
                    .map(AnalysisResponse::from)
                    .orElseThrow(() -> new IfcModelNotFoundException(modelId));
        }
        UUID runId = run.getId();
        try {
            executor.execute(() -> execute(runId));
        } catch (TaskRejectedException e) {
            runs.deleteById(runId);
            throw new ServiceUnavailableException(
                    "Há análises demais na fila. Tente de novo em alguns minutos.");
        }
        return AnalysisResponse.from(run);
    }

    @Transactional(readOnly = true)
    public AnalysisResponse get(UUID id) {
        return runs.findById(id)
                .map(AnalysisResponse::from)
                .orElseThrow(() -> new ValidationRunNotFoundException(id));
    }

    /** Análises do modelo, da mais recente para a mais antiga. */
    @Transactional(readOnly = true)
    public Page<AnalysisResponse> list(UUID modelId, Pageable pageable) {
        if (!models.existsById(modelId)) {
            throw new IfcModelNotFoundException(modelId);
        }
        Pageable sorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), NEWEST_FIRST);
        return runs.findByModelId(modelId, sorted).map(AnalysisResponse::from);
    }

    /** Processa a análise. Roda numa thread do executor de análises. */
    void execute(UUID runId) {
        ValidationRun run = runs.findById(runId).orElse(null);
        IfcModel model = run == null ? null : models.findById(run.getModelId()).orElse(null);
        if (run == null || model == null) {
            return; // Modelo ou projeto excluído antes de a análise começar.
        }
        try {
            run.start();
            run = runs.saveAndFlush(run);
            try {
                EngineInspection result = engine.inspect(model.getStorageKey(), model.getSha256());
                run.succeed(result.engineVersion(), result.ifcopenshellVersion(),
                        result.metadata().toModelMetadata());
            } catch (BimEngineException e) {
                log.warn("Análise {} do modelo {} falhou: {} {}", runId, model.getId(), e.code(), e.getMessage());
                run.fail(e.code(), e.getMessage(), e.engineVersion());
            } catch (RuntimeException e) {
                log.error("Erro inesperado na análise {} do modelo {}", runId, model.getId(), e);
                run.fail(INTERNAL_ERROR, "Erro inesperado ao processar a análise", null);
            }
            runs.saveAndFlush(run);
        } catch (ObjectOptimisticLockingFailureException e) {
            // O registro sumiu (modelo excluído) ou foi encerrado por outro processo.
            log.info("Análise {} não foi gravada: registro removido ou alterado durante o processamento", runId);
        }
    }

    /**
     * Na subida do backend, nenhuma análise pode estar em andamento: as que ficaram abertas
     * foram interrompidas por um reinício e são marcadas como falhas.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void failInterruptedRuns() {
        int count = runs.failOpenRuns(Instant.now(), INTERRUPTED,
                "A análise foi interrompida porque o backend reiniciou. Solicite uma nova análise.");
        if (count > 0) {
            log.warn("{} análises interrompidas por reinício foram marcadas como falhas", count);
        }
    }
}
