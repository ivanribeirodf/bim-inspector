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
| POST   | `/api/v1/projects/{id}/models`   | Enviar modelo IFC       | Implementado   |
| GET    | `/api/v1/projects/{id}/models`   | Listar modelos          | Implementado   |
| GET    | `/api/v1/models/{id}`            | Consultar modelo        | Implementado   |
| POST   | `/api/v1/models/{id}/analyses`   | Solicitar análise       | Implementado   |
| GET    | `/api/v1/models/{id}/analyses`   | Listar análises         | Implementado   |
| GET    | `/api/v1/analyses/{id}`          | Consultar resultado     | Implementado   |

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

`GET` responde `200` com o projeto; `DELETE` responde `204`. Ambos respondem `404` se o projeto não existe e `400` se o id não é um UUID. Excluir um projeto exclui também os seus modelos e os arquivos deles no armazenamento.

## Modelos IFC

### `POST /api/v1/projects/{id}/models`

Recebe `multipart/form-data` com o arquivo no campo `file`.

```bash
curl -F file=@aurora-arquitetura.ifc http://localhost:8080/api/v1/projects/{id}/models
```

Validações (seção 10 do documento de visão: não confiar só na extensão):

| O que              | Regra                                                                                     | Erro  |
| ------------------ | ----------------------------------------------------------------------------------------- | ----- |
| Extensão           | `.ifc`. `.ifczip` e `.ifcxml` ainda não são aceitos                                        | `400` |
| Nome               | Até 255 caracteres; caminhos enviados pelo navegador são descartados                        | `400` |
| Tamanho            | Maior que zero e até `UPLOAD_MAX_FILE_SIZE` (padrão 500 MB)                                 | `400` / `413` |
| Conteúdo (início)  | Texto, sem bytes binários, começando com `ISO-10303-21;` e uma seção `HEADER` com `FILE_DESCRIPTION`, `FILE_NAME` e `FILE_SCHEMA`, terminada por `ENDSEC;` nos primeiros 64 KB | `400` |
| Esquema            | `FILE_SCHEMA` declara IFC2X3, IFC4 ou IFC4X1 a IFC4X3 (com sufixos como `IFC4X3_ADD2`)      | `400` |
| Conteúdo (fim)     | Termina com `END-ISO-10303-21;`, o que barra arquivos cortados no meio                      | `400` |

Responde `201` com o modelo e `Location: /api/v1/models/{id}`:

```json
{
  "id": "5c3a1d7e-2b4f-4e6a-9c8d-1f2e3a4b5c6d",
  "projectId": "fee8cc3d-e7d5-4b1f-9bdb-bfa21be9338b",
  "originalFilename": "aurora-arquitetura.ifc",
  "sizeBytes": 18734211,
  "sha256": "9f2c…",
  "ifcSchema": "IFC4",
  "status": "UPLOADED",
  "uploadedAt": "2026-12-21T17:20:41.118302Z"
}
```

Outros erros: `404` se o projeto não existe e `503` se o armazenamento de objetos está fora do ar. O `sha256` é calculado pelo backend sobre os bytes gravados.

### `GET /api/v1/projects/{id}/models`

Lista paginada dos modelos do projeto, do envio mais recente para o mais antigo. Parâmetros `page` e `size` (padrão 20, máximo 100), no mesmo formato de página dos projetos. `404` se o projeto não existe.

### `GET /api/v1/models/{id}`

`200` com o modelo, `404` se não existe.

## Análises

### `POST /api/v1/models/{id}/analyses`

Registra a análise e responde `202 Accepted` na hora, com `Location: /api/v1/analyses/{analysisId}` e a execução em `PENDING`. O BIM Engine abre o modelo em segundo plano. Se o modelo já tem uma análise em `PENDING` ou `RUNNING`, devolve essa em vez de criar outra. `404` se o modelo não existe; `503` se a fila de análises está cheia.

### `GET /api/v1/analyses/{id}`

`200` com a execução; `404` se não existe. O cliente consulta até `status` ser `SUCCEEDED` ou `FAILED`.

```json
{
  "id": "5397b468-0d45-44af-b555-ce7cf3e3174c",
  "modelId": "21b2c3b0-887c-4916-8d26-095cd15db410",
  "status": "SUCCEEDED",
  "requestedAt": "2026-12-21T19:00:38.512Z",
  "startedAt": "2026-12-21T19:00:38.530Z",
  "finishedAt": "2026-12-21T19:00:38.828Z",
  "engineVersion": "0.2.0",
  "ifcopenshellVersion": "0.9.0.post1",
  "durationMs": 298,
  "errorCode": null,
  "errorMessage": null,
  "metadata": {
    "schema": "IFC4",
    "schemaIdentifier": "IFC4",
    "header": {
      "name": "pequeno-ifc4.ifc", "timeStamp": "2026-12-21T12:00:00",
      "authors": ["Ana Souza"], "organizations": ["Escritorio Exemplo"],
      "preprocessorVersion": "IfcOpenShell 0.8", "originatingSystem": "Ferramenta Exemplo 2026",
      "authorization": null, "description": ["ViewDefinition [ReferenceView_V1.2]"]
    },
    "applications": [{ "name": "Ferramenta Exemplo", "version": "2026.1", "identifier": "FERR-EX", "developer": "Fornecedor Exemplo" }],
    "authors": [{ "person": "Ana Souza", "organization": "Escritorio Exemplo" }],
    "project": { "globalId": "0YvctVUKr0kugbFTf53O9L", "name": "Edificio Aurora", "longName": "Torre A", "description": "Projeto executivo", "phase": "Executivo" },
    "totalEntities": 23,
    "totalProducts": 9,
    "productCounts": [{ "type": "IfcWall", "count": 3 }, { "type": "IfcBuildingStorey", "count": 2 }],
    "entityCounts": [{ "type": "IfcRelAggregates", "count": 3 }, { "type": "IfcWall", "count": 3 }]
  }
}
```

Em `FAILED`, `metadata` é `null` e `errorCode` diz o motivo: os códigos do BIM Engine (`INVALID_IFC`, `RESOURCE_LIMIT`, `TIMEOUT`, `MODEL_NOT_FOUND`, `CHECKSUM_MISMATCH`, `FILE_TOO_LARGE`, `STORAGE_UNAVAILABLE`, `BUSY`), `ENGINE_UNAVAILABLE` (motor fora do ar), `ENGINE_ERROR` (resposta inesperada) ou `INTERRUPTED` (backend reiniciou durante a análise).

### `GET /api/v1/models/{id}/analyses`

Lista paginada das análises do modelo, da mais recente para a mais antiga (`page`, `size`). `404` se o modelo não existe.

## BIM Engine

Serviço interno, chamado só pelo backend. Documentação em `http://localhost:8000/docs`.

| Método | Endpoint  | Descrição                                               |
| ------ | --------- | ------------------------------------------------------- |
| GET    | `/health` | Status, versão do serviço, do Python e do IfcOpenShell  |
| POST   | `/v1/inspections` | Corpo `{"storage_key": "...", "sha256": "..."}`. Lê o modelo do armazenamento e devolve os metadados (`snake_case`) com `engine_version` e `ifcopenshell_version`. Erros: `{"code", "message", "engine_version"}` |
