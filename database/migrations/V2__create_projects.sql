-- Fase 2: cadastro de projetos (empreendimentos BIM).
CREATE TABLE projects (
    id          UUID          PRIMARY KEY,
    name        VARCHAR(150)  NOT NULL,
    code        VARCHAR(50),
    description VARCHAR(2000),
    created_at  TIMESTAMPTZ   NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0
);

-- O código é opcional, mas quando informado não pode se repetir (sem diferenciar maiúsculas).
CREATE UNIQUE INDEX uk_projects_code ON projects (LOWER(code)) WHERE code IS NOT NULL;

CREATE INDEX idx_projects_name ON projects (LOWER(name));
