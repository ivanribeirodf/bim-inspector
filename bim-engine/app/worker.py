"""Processo isolado que abre um IFC e imprime os metadados em JSON na saída padrão.

Uso: ``python -m app.worker <caminho> <memoria_mb> <cpu_segundos>``. Os limites de recursos
são aplicados antes de importar o IfcOpenShell, então valem para todo o processamento. O
processo pai (``app.sandbox``) não passa credenciais nem outras variáveis de ambiente.

Códigos de saída: 0 sucesso; 2 arquivo IFC inválido; 3 memória esgotada; 4 erro inesperado.
"""

import json
import resource
import sys

EXIT_INVALID_IFC = 2
EXIT_OUT_OF_MEMORY = 3
EXIT_UNEXPECTED = 4


def _limit(kind: int, value: int) -> None:
    resource.setrlimit(kind, (value, value))


def _fail(code: int, message: str) -> None:
    sys.stdout.write(json.dumps({"error": message}))
    sys.stdout.flush()
    sys.exit(code)


def main(argv: list[str]) -> None:
    path, memory_mb, cpu_seconds = argv[1], int(argv[2]), int(argv[3])
    _limit(resource.RLIMIT_AS, memory_mb * 1024 * 1024)
    # Limite rígido um pouco acima do flexível: o SIGXCPU chega antes do SIGKILL.
    resource.setrlimit(resource.RLIMIT_CPU, (cpu_seconds, cpu_seconds + 5))
    _limit(resource.RLIMIT_CORE, 0)

    try:
        import ifcopenshell

        from app.inspection import inspect_model
    except (MemoryError, ImportError, OSError):
        # Sem limite o import funciona; com ele, falha ao mapear as bibliotecas nativas.
        _fail(EXIT_OUT_OF_MEMORY, "Memória insuficiente para carregar o IfcOpenShell no limite configurado")

    try:
        model = ifcopenshell.open(path)
    except MemoryError:
        _fail(EXIT_OUT_OF_MEMORY, "O modelo excede o limite de memória da análise")
    except Exception as error:  # noqa: BLE001 - o IfcOpenShell levanta vários tipos
        _fail(EXIT_INVALID_IFC, f"O IfcOpenShell não conseguiu abrir o arquivo: {error}")

    try:
        result = inspect_model(model)
    except MemoryError:
        _fail(EXIT_OUT_OF_MEMORY, "O modelo excede o limite de memória da análise")
    except Exception as error:  # noqa: BLE001
        _fail(EXIT_UNEXPECTED, f"Falha ao extrair os metadados: {type(error).__name__}: {error}")

    sys.stdout.write(json.dumps(result, ensure_ascii=False))
    sys.stdout.flush()


if __name__ == "__main__":
    main(sys.argv)
