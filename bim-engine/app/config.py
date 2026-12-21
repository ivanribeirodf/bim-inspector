from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Configuração lida de variáveis de ambiente com prefixo BIM_ENGINE_."""

    model_config = SettingsConfigDict(env_prefix="BIM_ENGINE_")

    service_name: str = "bim-engine"
    log_level: str = "info"

    # Armazenamento de objetos (S3) de onde os modelos são lidos.
    storage_url: str = "http://localhost:9000"
    storage_access_key: str = "biminspector"
    storage_secret_key: str = "biminspector-dev"
    storage_bucket: str = "bim-models"
    storage_region: str = "us-east-1"

    # Limites do processamento (seção 10 do documento de visão). Cada análise roda num
    # processo separado, com memória e CPU limitadas e prazo total.
    max_file_size_mb: int = 500
    memory_limit_mb: int = 1536
    cpu_time_limit_seconds: int = 300
    timeout_seconds: int = 600
    max_concurrent_inspections: int = 2
    # Quanto tempo uma análise espera por vaga antes de ser recusada como ocupada.
    queue_timeout_seconds: int = 30
    work_dir: str | None = None


settings = Settings()
