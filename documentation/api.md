# API

Base: `/api/v1`. A documentação interativa fica em `http://localhost:8080/swagger-ui.html` (OpenAPI em `/v3/api-docs`).

## Rotas

| Método | Endpoint                         | Descrição               | Status         |
| ------ | -------------------------------- | ----------------------- | -------------- |
| GET    | `/api/v1/health`                 | Verificar saúde da API  | Implementado   |
| POST   | `/api/v1/projects`               | Criar projeto           | Fase 2         |
| GET    | `/api/v1/projects`               | Listar projetos         | Fase 2         |
| GET    | `/api/v1/projects/{id}`          | Consultar projeto       | Fase 2         |
| PUT    | `/api/v1/projects/{id}`          | Atualizar projeto       | Fase 2         |
| DELETE | `/api/v1/projects/{id}`          | Excluir projeto         | Fase 2         |
| POST   | `/api/v1/projects/{id}/models`   | Enviar modelo IFC       | Fase 3         |
| GET    | `/api/v1/models/{id}`            | Consultar modelo        | Fase 3         |
| POST   | `/api/v1/models/{id}/analyses`   | Solicitar análise       | Fase 4         |
| GET    | `/api/v1/analyses/{id}`          | Consultar resultado     | Fase 4         |

## `GET /api/v1/health`

`200 OK` quando a API e todas as dependências estão no ar; `503 Service Unavailable` com o mesmo formato quando alguma está fora.

```json
{
  "status": "UP",
  "service": "backend",
  "version": "0.1.0",
  "timestamp": "2026-12-21T14:09:40.400Z",
  "components": {
    "database": { "status": "UP" },
    "storage": { "status": "UP" },
    "bimEngine": { "status": "DOWN", "details": "ResourceAccessException" }
  }
}
```

## BIM Engine

Serviço interno, chamado só pelo backend. Documentação em `http://localhost:8000/docs`.

| Método | Endpoint  | Descrição                                               |
| ------ | --------- | ------------------------------------------------------- |
| GET    | `/health` | Status, versão do serviço, do Python e do IfcOpenShell  |
