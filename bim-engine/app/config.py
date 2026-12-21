from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Configuração lida de variáveis de ambiente com prefixo BIM_ENGINE_."""

    model_config = SettingsConfigDict(env_prefix="BIM_ENGINE_")

    service_name: str = "bim-engine"
    log_level: str = "info"


settings = Settings()
