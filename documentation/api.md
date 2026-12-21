# API

Base: `/api/v1`. A documentação interativa fica em `http://localhost:8080/swagger-ui.html` (OpenAPI em `/v3/api-docs`).

## Rotas

| Método | Endpoint                         | Descrição               | Status         |
| ------ | -------------------------------- | ----------------------- | -------------- |
| GET    | `/api/v1/health`                 | Verificar saúde da API  | Implementado   |
| POST   | `/api/v1/projects`               | Criar projeto           | Implementado   |
| GET    | `/api/v1/projects`               | Listar projetos         | Implementado   |
| GET    | `/api/v1/projects/{id}`          | Consultar projeto       | Implementado   |
| PUT    | `/api/v1/projects/{id}`          | Atualizar projeto       | Implementado   |
| DELETE | `/api/v1/projects/{id}`          | Excluir projeto         | Implementado   |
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

## Projetos

Erros seguem a RFC 9457 (`application/problem+json`), com `title` e `detail` em português.

### Campos

| Campo         | Tipo     | Regras                                                                       |
| ------------- | -------- | ---------------------------------------------------------------------------- |
| `name`        | texto    | Obrigatório, até 150 caracteres                                              |
| `code`        | texto    | Opcional, até 50 caracteres (letras, números, `.` `_` `-` `/`), único sem diferenciar maiúsculas |
| `description` | texto    | Opcional, até 2000 caracteres                                                |

Espaços nas pontas são removidos e textos vazios viram `null`. `id`, `createdAt` e `updatedAt` são gerados pelo backend.

### `GET /api/v1/projects`

Parâmetros: `search` (trecho do nome ou do código), `page` (a partir de 0), `size` (padrão 20, máximo 100) e `sort` (`name`, `code`, `createdAt` ou `updatedAt`, com `,asc` ou `,desc`; padrão `name,asc`). Outro campo em `sort` devolve `400`.

```json
{
  "content": [
    {
      "id": "fee8cc3d-e7d5-4b1f-9bdb-bfa21be9338b",
      "name": "Edifício Residencial Aurora",
      "code": "AUR-001",
      "description": "Torre A, 22 pavimentos",
      "createdAt": "2026-12-21T15:09:13.283774Z",
      "updatedAt": "2026-12-21T15:09:13.283774Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

### `POST /api/v1/projects` e `PUT /api/v1/projects/{id}`

```json
{ "name": "Edifício Residencial Aurora", "code": "AUR-001", "description": "Torre A, 22 pavimentos" }
```

O `POST` responde `201` com o projeto e o cabeçalho `Location`; o `PUT` substitui os três campos e responde `200`. Erros:

- `400` com `errors` por campo quando a validação falha:

  ```json
  {
    "title": "Dados inválidos",
    "status": 400,
    "detail": "Um ou mais campos não passaram na validação",
    "errors": { "name": "O nome é obrigatório" }
  }
  ```

- `404` quando o projeto não existe (só no `PUT`).
- `409` quando o código já pertence a outro projeto.

### `GET /api/v1/projects/{id}` e `DELETE /api/v1/projects/{id}`

`GET` responde `200` com o projeto; `DELETE` responde `204`. Ambos respondem `404` se o projeto não existe e `400` se o id não é um UUID.

## BIM Engine

Serviço interno, chamado só pelo backend. Documentação em `http://localhost:8000/docs`.

| Método | Endpoint  | Descrição                                               |
| ------ | --------- | ------------------------------------------------------- |
| GET    | `/health` | Status, versão do serviço, do Python e do IfcOpenShell  |
