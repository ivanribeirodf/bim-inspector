import platform
from datetime import datetime, timezone
from typing import Literal

import ifcopenshell
from fastapi import FastAPI
from pydantic import BaseModel

from app import __version__
from app.config import settings

app = FastAPI(
    title="BIM Inspector - BIM Engine",
    version=__version__,
    description="Serviço de leitura, extração e validação de modelos IFC.",
)


class HealthResponse(BaseModel):
    status: Literal["UP"]
    service: str
    version: str
    timestamp: datetime
    python_version: str
    ifcopenshell_version: str


@app.get("/health", response_model=HealthResponse, tags=["health"])
def health() -> HealthResponse:
    """Indica que o serviço está no ar e qual versão do IfcOpenShell está em uso."""
    return HealthResponse(
        status="UP",
        service=settings.service_name,
        version=__version__,
        timestamp=datetime.now(timezone.utc),
        python_version=platform.python_version(),
        ifcopenshell_version=ifcopenshell.version,
    )
