-- Fase 4: execuções de análise de um modelo IFC pelo BIM Engine. Cada execução registra
-- status, datas, versão do motor e o resultado (metadados extraídos) ou o erro.
CREATE TABLE validation_runs (
    id                   UUID          PRIMARY KEY,
    model_id             UUID          NOT NULL REFERENCES ifc_models (id) ON DELETE CASCADE,
    status               VARCHAR(20)   NOT NULL,
    requested_at         TIMESTAMPTZ   NOT NULL,
    started_at           TIMESTAMPTZ,
    finished_at          TIMESTAMPTZ,
    engine_version       VARCHAR(50),
    ifcopenshell_version VARCHAR(50),
    duration_ms          BIGINT,
    error_code           VARCHAR(50),
    error_message        VARCHAR(2000),
    metadata             JSONB,
    version              BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX idx_validation_runs_model ON validation_runs (model_id, requested_at DESC);
-- No máximo uma análise em andamento por modelo.
CREATE UNIQUE INDEX uq_validation_runs_open ON validation_runs (model_id) WHERE status IN ('PENDING', 'RUNNING');
