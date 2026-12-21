-- Fase 3: modelos IFC enviados para um projeto. O arquivo fica no armazenamento de objetos
-- (bucket bim-models); aqui ficam só os metadados e a chave do objeto.
CREATE TABLE ifc_models (
    id                UUID          PRIMARY KEY,
    project_id        UUID          NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    original_filename VARCHAR(255)  NOT NULL,
    size_bytes        BIGINT        NOT NULL CHECK (size_bytes > 0),
    sha256            VARCHAR(64)   NOT NULL,
    ifc_schema        VARCHAR(30)   NOT NULL,
    storage_key       VARCHAR(500)  NOT NULL UNIQUE,
    status            VARCHAR(30)   NOT NULL,
    uploaded_at       TIMESTAMPTZ   NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX idx_ifc_models_project ON ifc_models (project_id, uploaded_at DESC);
