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
- `GET /actuator/health/liveness` é usado pelo health check do container, para que uma dependência fora do ar não derrube o backend.

### BIM Engine

- Python 3.12, FastAPI, Pydantic e IfcOpenShell.
- Isolado do backend e com limite de recursos no Compose (2 GB de memória, 2 CPUs).
- Não acessa o banco; recebe trabalho do backend e devolve resultados estruturados.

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
| 3    | Upload IFC e armazenamento S3           | Em revisão  |
| 4    | Integração Python/IfcOpenShell          | A fazer     |
| 5    | Extração de propriedades e entidades    | A fazer     |
| 6    | Regras básicas de validação             | A fazer     |
| 7    | Dashboard e relatórios                  | A fazer     |
| 8    | Testes, documentação e demonstração     | A fazer     |
