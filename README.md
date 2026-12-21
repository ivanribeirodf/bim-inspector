# BIM Inspector

Plataforma web para inspeção, análise e controle de qualidade de modelos BIM, com foco inicial em arquivos **IFC**.

> Status: fase 4 do MVP (análise dos modelos com IfcOpenShell). Ver o [plano de desenvolvimento](documentation/architecture.md#plano-de-desenvolvimento).

## Arquitetura

| Serviço      | Pasta         | Tecnologia                                 | Porta local | Health check                     |
| ------------ | ------------- | ------------------------------------------ | ----------- | -------------------------------- |
| `frontend`   | `frontend/`   | React 19 + TypeScript + Vite, servido por Nginx | 3000   | `GET /health`                    |
| `backend`    | `backend/`    | Java 21 + Spring Boot 3.5                  | 8080        | `GET /api/v1/health`             |
| `bim-engine` | `bim-engine/` | Python 3.12 + FastAPI + IfcOpenShell       | 8000        | `GET /health`                    |
| `postgres`   | —             | PostgreSQL 17                              | 5432        | `pg_isready`                     |
| `storage`    | —             | RustFS (armazenamento de objetos S3)       | 9000 / 9001 | `GET /health`                    |

O `GET /api/v1/health` do backend verifica também o banco, o armazenamento e o BIM Engine. Responde `200` com `status: UP` quando tudo está no ar e `503` com `status: DEGRADED` e o detalhe de cada componente quando algo falha. A aba "Status dos serviços" do frontend mostra esse status. A página inicial lista os projetos, com busca, criação, edição e exclusão. Cada projeto tem uma página com o envio de modelos `.ifc` e a lista dos modelos já enviados. Cada modelo tem uma página com o botão "Analisar modelo": o BIM Engine abre o arquivo com o IfcOpenShell, num processo isolado e com limites de memória, CPU e tempo, e a página mostra esquema, aplicação de origem, autoria e a contagem de elementos por classe, além do histórico de análises (rotas em [documentation/api.md](documentation/api.md)).

Mais detalhes em [documentation/architecture.md](documentation/architecture.md).

### Por que RustFS e não MinIO

O documento de visão previa MinIO. Em 2025 a MinIO deixou de publicar imagens da edição comunitária (Docker Hub e Quay) e arquivou o repositório. Usamos o [RustFS](https://github.com/rustfs/rustfs) (Apache 2.0), que expõe a mesma API S3 e as mesmas portas. O backend fala S3 pelo SDK da AWS, então trocar de provedor (RustFS, SeaweedFS, Garage, AWS S3) exige só mudar a configuração.

## Como rodar

Pré-requisito: Docker com o plugin Compose.

```bash
cp .env.example .env    # opcional: ajuste senhas e portas
docker compose up -d --build
docker compose ps       # todos os serviços devem aparecer como "healthy"
```

Depois abra:

- Aplicação: http://localhost:3000
- API (Swagger UI): http://localhost:8080/swagger-ui.html
- BIM Engine (OpenAPI): http://localhost:8000/docs
- Console do armazenamento: http://localhost:9001 (usuário e senha de `STORAGE_ACCESS_KEY` / `STORAGE_SECRET_KEY`)

Para parar: `docker compose down` (acrescente `-v` para apagar os volumes do banco e do armazenamento).

## Desenvolvimento local, sem Docker para as aplicações

Suba só a infraestrutura com `docker compose up -d postgres storage` e rode cada aplicação na sua máquina.

**Backend** (Java 21, Maven 3.9+)

```bash
cd backend
mvn spring-boot:run
mvn verify            # testes (os de integração usam Testcontainers e precisam de Docker)
```

**BIM Engine** (Python 3.12)

```bash
cd bim-engine
python -m venv .venv && source .venv/bin/activate
pip install -r requirements-dev.txt
uvicorn app.main:app --reload --port 8000
pytest                # testes
```

**Frontend** (Node 22)

```bash
cd frontend
npm install
npm run dev           # http://localhost:5173, com /api encaminhado para localhost:8080
npm run lint && npm test && npm run build
```

## Estrutura do repositório

```text
bim-inspector/
├── backend/                 API Spring Boot (projetos, modelos, regras, análises)
├── frontend/                Aplicação React
├── bim-engine/              Serviço FastAPI de processamento IFC
├── database/migrations/     Migrações Flyway (empacotadas no backend)
├── infrastructure/docker/   Configurações de infraestrutura (Nginx)
├── documentation/           Arquitetura, API e requisitos BIM
├── docker-compose.yml
└── .env.example
```

## Migrações de banco

As migrações ficam em `database/migrations` e seguem o padrão do Flyway (`V<n>__descricao.sql`). O build do backend as copia para o classpath, e o Flyway as aplica na inicialização.

## Próximos passos

1. Fase 5: extração de propriedades e entidades dos modelos enviados.
2. Fase 6: regras básicas de validação.
