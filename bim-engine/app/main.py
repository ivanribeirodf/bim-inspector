import logging
import platform
import tempfile
import threading
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Literal

import ifcopenshell
from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from app import __version__, storage
from app.config import settings
from app.errors import ErrorCode, InspectionError
from app.sandbox import run_inspection

log = logging.getLogger("bim_engine")

app = FastAPI(
    title="BIM Inspector - BIM Engine",
    version=__version__,
    description="Serviço de leitura, extração e validação de modelos IFC.",
)

_slots = threading.BoundedSemaphore(settings.max_concurrent_inspections)


class HealthResponse(BaseModel):
    status: Literal["UP"]
    service: str
    version: str
    timestamp: datetime
    python_version: str
    ifcopenshell_version: str


class ErrorResponse(BaseModel):
    code: ErrorCode
    message: str
    engine_version: str


class InspectionRequest(BaseModel):
    storage_key: str = Field(
        description="Chave do modelo no bucket, como o backend gravou no upload",
        examples=["projects/3f7c.../models/9a1b....ifc"],
    )
    sha256: str | None = Field(
        default=None,
        pattern=r"^[0-9a-fA-F]{64}$",
        description="SHA-256 registrado no upload; se informado, o arquivo baixado é conferido",
    )


class HeaderInfo(BaseModel):
    name: str | None
    time_stamp: str | None
    authors: list[str]
    organizations: list[str]
    preprocessor_version: str | None
    originating_system: str | None
    authorization: str | None
    description: list[str]


class ApplicationInfo(BaseModel):
    name: str | None
    version: str | None
    identifier: str | None
    developer: str | None


class AuthorInfo(BaseModel):
    person: str | None
    organization: str | None


class ProjectInfo(BaseModel):
    global_id: str | None
    name: str | None
    long_name: str | None
    description: str | None
    phase: str | None


class ModelMetadata(BaseModel):
    schema_: str = Field(alias="schema", serialization_alias="schema")
    schema_identifier: str
    header: HeaderInfo
    applications: list[ApplicationInfo]
    authors: list[AuthorInfo]
    project: ProjectInfo | None
    total_entities: int
    total_products: int
    product_counts: dict[str, int] = Field(description="Subtipos de IfcProduct por classe")
    entity_counts: dict[str, int] = Field(description="Todas as instâncias por classe exata")


class InspectionResponse(BaseModel):
    engine_version: str
    ifcopenshell_version: str
    started_at: datetime
    finished_at: datetime
    duration_ms: int
    file_size_bytes: int
    metadata: ModelMetadata


def _error(code: ErrorCode, message: str) -> dict[str, str]:
    return {"code": code, "message": message, "engine_version": __version__}


@app.exception_handler(InspectionError)
async def inspection_error_handler(_: Request, error: InspectionError) -> JSONResponse:
    return JSONResponse(status_code=error.status_code, content=_error(error.code, error.message))


@app.exception_handler(RequestValidationError)
async def validation_error_handler(_: Request, error: RequestValidationError) -> JSONResponse:
    fields = ", ".join(".".join(str(part) for part in item["loc"][1:]) for item in error.errors())
    return JSONResponse(
        status_code=400,
        content=_error(ErrorCode.INVALID_REQUEST, f"Requisição inválida: {fields}"),
    )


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


_ERRORS = {
    status: {"model": ErrorResponse}
    for status in (400, 404, 413, 422, 500, 503)
}


@app.post(
    "/v1/inspections",
    response_model=InspectionResponse,
    response_model_by_alias=True,
    responses=_ERRORS,
    tags=["inspections"],
)
def inspect(request: InspectionRequest) -> InspectionResponse:
    """Baixa o modelo do armazenamento, abre com o IfcOpenShell num processo isolado e
    devolve os metadados: esquema, autoria, aplicação de origem e contagem por entidade."""
    if not storage.STORAGE_KEY.fullmatch(request.storage_key):
        raise InspectionError(ErrorCode.INVALID_REQUEST, "Chave de armazenamento inválida", 400)
    if not _slots.acquire(timeout=settings.queue_timeout_seconds):
        raise InspectionError(
            ErrorCode.BUSY, "O BIM Engine está ocupado com outras análises. Tente de novo em instantes.", 503
        )
    try:
        started_at = datetime.now(timezone.utc)
        clock = time.monotonic()
        with tempfile.TemporaryDirectory(prefix="inspection-", dir=settings.work_dir) as tmp:
            work_dir = Path(tmp)
            path = work_dir / "model.ifc"
            size = storage.download(request.storage_key, path, request.sha256)
            metadata = run_inspection(path, work_dir)
        duration_ms = int((time.monotonic() - clock) * 1000)
        log.info("Análise de %s concluída em %d ms", request.storage_key, duration_ms)
        return InspectionResponse(
            engine_version=__version__,
            ifcopenshell_version=ifcopenshell.version,
            started_at=started_at,
            finished_at=datetime.now(timezone.utc),
            duration_ms=duration_ms,
            file_size_bytes=size,
            metadata=ModelMetadata.model_validate(metadata),
        )
    finally:
        _slots.release()
