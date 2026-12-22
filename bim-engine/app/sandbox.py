"""Executa a leitura do IFC num processo separado, com limites de memória, CPU e tempo.

O IfcOpenShell é código nativo: um arquivo malformado ou enorme pode consumir toda a memória
ou travar. Isolar em outro processo protege o serviço, e o processo filho não recebe as
credenciais do armazenamento nem outras variáveis de ambiente.
"""

import json
import os
import signal
import subprocess
import sys
from pathlib import Path
from typing import Any

from app import worker
from app.config import settings
from app.errors import ErrorCode, InspectionError

APP_ROOT = Path(__file__).resolve().parent.parent


def _child_env(work_dir: Path) -> dict[str, str]:
    return {
        "PATH": os.environ.get("PATH", "/usr/bin:/bin"),
        "HOME": str(work_dir),
        "LANG": "C.UTF-8",
        "PYTHONIOENCODING": "utf-8",
        "PYTHONDONTWRITEBYTECODE": "1",
        # Uma thread só nas bibliotecas numéricas: menos memória reservada e CPU previsível.
        "OPENBLAS_NUM_THREADS": "1",
        "OMP_NUM_THREADS": "1",
        "MKL_NUM_THREADS": "1",
    }


def _error_message(stdout: str) -> str | None:
    try:
        return json.loads(stdout).get("error")
    except (ValueError, AttributeError):
        return None


def run_inspection(path: Path, work_dir: Path) -> dict[str, Any]:
    command = [
        sys.executable,
        "-m",
        "app.worker",
        str(path),
        str(settings.memory_limit_mb),
        str(settings.cpu_time_limit_seconds),
    ]
    try:
        completed = subprocess.run(
            command,
            cwd=APP_ROOT,
            env=_child_env(work_dir),
            stdin=subprocess.DEVNULL,
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=settings.timeout_seconds,
        )
    except subprocess.TimeoutExpired as error:
        raise InspectionError(
            ErrorCode.TIMEOUT,
            f"A análise passou do tempo limite de {settings.timeout_seconds} s e foi interrompida",
            422,
        ) from error

    code = completed.returncode
    if code == 0:
        return json.loads(completed.stdout)
    message = _error_message(completed.stdout)
    if code == worker.EXIT_INVALID_IFC:
        raise InspectionError(ErrorCode.INVALID_IFC, message or "Arquivo IFC inválido", 422)
    if code == worker.EXIT_OUT_OF_MEMORY:
        raise InspectionError(
            ErrorCode.RESOURCE_LIMIT,
            message or f"O modelo excede o limite de memória da análise ({settings.memory_limit_mb} MB)",
            422,
        )
    if code in (-signal.SIGXCPU, -signal.SIGKILL):
        raise InspectionError(
            ErrorCode.RESOURCE_LIMIT,
            f"A análise excedeu o limite de CPU ({settings.cpu_time_limit_seconds} s) ou de memória "
            "e foi interrompida",
            422,
        )
    if code < 0:
        # SIGABRT e SIGSEGV vêm em geral de falta de memória no código nativo ou de arquivo corrompido.
        raise InspectionError(
            ErrorCode.RESOURCE_LIMIT,
            f"O processo de análise foi interrompido pelo sinal {signal.Signals(-code).name}, "
            "provavelmente por falta de memória ou arquivo corrompido",
            422,
        )
    raise InspectionError(
        ErrorCode.INTERNAL_ERROR,
        message or f"O processo de análise terminou com código {code}: {completed.stderr[-500:]}",
        500,
    )
