"""Leitura dos modelos IFC no armazenamento de objetos (S3, RustFS no ambiente local)."""

import hashlib
import re
from functools import lru_cache
from pathlib import Path

import boto3
from botocore.config import Config
from botocore.exceptions import BotoCoreError, ClientError

from app.config import settings
from app.errors import ErrorCode, InspectionError

# Só as chaves que o backend gera para modelos: impede ler outros objetos do bucket.
STORAGE_KEY = re.compile(
    r"projects/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    r"/models/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\.ifc"
)


@lru_cache(maxsize=1)
def _client():
    return boto3.client(
        "s3",
        endpoint_url=settings.storage_url,
        aws_access_key_id=settings.storage_access_key,
        aws_secret_access_key=settings.storage_secret_key,
        region_name=settings.storage_region,
        config=Config(
            s3={"addressing_style": "path"},
            connect_timeout=5,
            read_timeout=120,
            retries={"max_attempts": 3, "mode": "standard"},
            request_checksum_calculation="when_required",
            response_checksum_validation="when_required",
        ),
    )


def download(key: str, destination: Path, expected_sha256: str | None = None) -> int:
    """Baixa o objeto para ``destination`` e devolve o tamanho em bytes.

    Recusa objetos acima do limite antes de baixar e confere o SHA-256 quando informado.
    """
    client = _client()
    max_bytes = settings.max_file_size_mb * 1024 * 1024
    try:
        head = client.head_object(Bucket=settings.storage_bucket, Key=key)
    except ClientError as error:
        if error.response.get("Error", {}).get("Code") in {"404", "NoSuchKey", "NotFound"}:
            raise InspectionError(
                ErrorCode.MODEL_NOT_FOUND, "Arquivo do modelo não encontrado no armazenamento", 404
            ) from error
        raise _unavailable(error) from error
    except BotoCoreError as error:
        raise _unavailable(error) from error

    size = head["ContentLength"]
    if size > max_bytes:
        raise InspectionError(
            ErrorCode.FILE_TOO_LARGE,
            f"O arquivo tem {size // (1024 * 1024)} MB e o limite da análise é {settings.max_file_size_mb} MB",
            413,
        )

    digest = hashlib.sha256()
    written = 0
    try:
        body = client.get_object(Bucket=settings.storage_bucket, Key=key)["Body"]
        with destination.open("wb") as out:
            for chunk in body.iter_chunks(1024 * 1024):
                written += len(chunk)
                if written > max_bytes:
                    raise InspectionError(
                        ErrorCode.FILE_TOO_LARGE, "O arquivo passa do limite de tamanho da análise", 413
                    )
                digest.update(chunk)
                out.write(chunk)
    except (BotoCoreError, ClientError) as error:
        raise _unavailable(error) from error

    if expected_sha256 and digest.hexdigest() != expected_sha256.lower():
        raise InspectionError(
            ErrorCode.CHECKSUM_MISMATCH,
            "O arquivo no armazenamento não confere com o SHA-256 registrado no envio",
            422,
        )
    return written


def _unavailable(error: Exception) -> InspectionError:
    return InspectionError(
        ErrorCode.STORAGE_UNAVAILABLE,
        f"Não foi possível ler o arquivo no armazenamento ({type(error).__name__})",
        503,
    )
