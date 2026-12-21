# Arquitetura

```text
                         USUÁRIO
                            |
                            v
                   FRONTEND (React)
                 Nginx em produção local
                            |
                       HTTP /api/*
                            |
                            v
                 BACKEND (Spring Boot)
              API, projetos, usuários, regras
                 /          |          \
                v           v           v
          POSTGRESQL     STORAGE S3     BIM ENGINE
          dados e        (RustFS)       (FastAPI +
          metadados      IFC, PDF       IfcOpenShell)
```

## Serviços

### Frontend

- React 19, TypeScript e Vite.
- Rotas com React Router: `/projetos` (lista, busca e exclusão), `/projetos/novo`, `/projetos/:id/editar` e `/status`.
- Testes com Vitest e Testing Library (`npm test`).
- Em desenvolvimento, o Vite encaminha `/api` para `localhost:8080`.
- No Docker, o Nginx serve o build estático e faz proxy de `/api/` para o backend (`infrastructure/docker/nginx/default.conf`).

### Backend

- Java 21, Spring Boot 3.5: Web, Data JPA, Validation, Actuator, Flyway e springdoc-openapi.
- Pacote base `br.com.biminspector`, organizado por funcionalidade (`health`, depois `project`, `model`, `analysis`).
- Configuração por variáveis de ambiente (`DB_URL`, `DB_USER`, `DB_PASSWORD`, `STORAGE_URL`, `BIM_ENGINE_URL`).
- Projetos em `br.com.biminspector.project` (entidade JPA, repositório, serviço e controller); erros da API no formato RFC 9457 em `br.com.biminspector.common`.
- Testes de integração com Testcontainers sobem um PostgreSQL real e validam as migrações e o mapeamento JPA (precisam de Docker).
- `GET /api/v1/health` agrega a saúde do banco, do armazenamento e do BIM Engine.
- Análises em `br.com.biminspector.analysis`: cada pedido cria uma `ValidationRun` (`PENDING` → `RUNNING` → `SUCCEEDED`/`FAILED`) e é processado em segundo plano por um executor com 2 threads e fila de 20. A execução guarda datas, duração, versão do BIM Engine e do IfcOpenShell, e os metadados em JSONB ou o código e a mensagem de erro. Na subida, execuções que ficaram abertas por um reinício são marcadas como `INTERRUPTED`.
- `GET /actuator/health/liveness` é usado pelo health check do container, para que uma dependência fora do ar não derrube o backend.

### BIM Engine

- Python 3.12, FastAPI, Pydantic e IfcOpenShell.
- Não acessa o banco; recebe do backend a chave do modelo, lê o arquivo direto do armazenamento S3 e devolve resultados estruturados.
- `POST /v1/inspections` abre o IFC com o IfcOpenShell e devolve esquema, cabeçalho, aplicação de origem, autoria (IfcOwnerHistory), dados do IfcProject e contagem por classe.
- Isolamento em duas camadas (seção 10 do documento de visão):
  - Contêiner: 2 GB de memória, 2 CPUs, 256 processos, sistema de arquivos só leitura (grava só em `/work` e num `/tmp` de 64 MB), sem capabilities e com `no-new-privileges`.
  - Cada análise roda num processo filho (`app.worker`) com limite de memória (`RLIMIT_AS`, padrão 1536 MB), de CPU (`RLIMIT_CPU`, padrão 300 s) e prazo total (padrão 600 s). O filho não recebe as credenciais do armazenamento nem outras variáveis de ambiente.
  - No máximo 2 análises ao mesmo tempo; o restante espera até 30 s por vaga e depois recebe `503 BUSY`.
  - Só aceita chaves no formato `projects/{uuid}/models/{uuid}.ifc`, recusa arquivos acima de 500 MB antes de baixar e confere o SHA-256 registrado no upload.
  - Os limites são configuráveis por variáveis `BIM_ENGINE_*` (ver `.env.example`).
- Erros com código estável (`INVALID_IFC`, `RESOURCE_LIMIT`, `TIMEOUT`, `MODEL_NOT_FOUND`, `FILE_TOO_LARGE`, `CHECKSUM_MISMATCH`, `STORAGE_UNAVAILABLE`, `BUSY`) e a versão do motor, que o backend grava na execução.

### PostgreSQL

- Dados estruturados. Arquivos IFC e relatórios não ficam no banco.
- Esquema versionado com Flyway (`database/migrations`).

### Armazenamento de objetos

- RustFS, compatível com a API S3 (substitui o MinIO previsto originalmente; ver README).
- Bucket padrão: `bim-models`, criado pelo backend no primeiro upload se ainda não existir.
- Chave de cada modelo: `projects/{projectId}/models/{modelId}.ifc`. O nome original do arquivo fica só no banco, para que nada vindo do usuário entre na chave.
- O backend grava o arquivo antes do registro no banco. Se o registro falhar, o objeto é removido; ao excluir um projeto, os arquivos dos seus modelos são removidos depois do commit.

## Plano de desenvolvimento

| Fase | Entrega                                 | Status      |
| ---- | --------------------------------------- | ----------- |
| 1    | Ambiente, repositório e infraestrutura  | Concluída   |
| 2    | CRUD de projetos e persistência         | Concluída   |
| 3    | Upload IFC e armazenamento S3           | Concluída   |
| 4    | Integração Python/IfcOpenShell          | Em revisão  |
| 5    | Extração de propriedades e entidades    | A fazer     |
| 6    | Regras básicas de validação             | A fazer     |
| 7    | Dashboard e relatórios                  | A fazer     |
| 8    | Testes, documentação e demonstração     | A fazer     |
