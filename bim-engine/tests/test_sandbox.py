import pytest

from app.config import settings
from app.errors import ErrorCode, InspectionError
from app.sandbox import run_inspection


def test_runs_in_child_process_and_returns_metadata(small_ifc, tmp_path):
    result = run_inspection(small_ifc, tmp_path)

    assert result["schema"] == "IFC4"
    assert result["total_products"] == 9


def test_invalid_file_is_reported_as_invalid_ifc(tmp_path):
    path = tmp_path / "falso.ifc"
    path.write_text("ISO-10303-21;\nHEADER;\nisto não é um cabeçalho\n")

    with pytest.raises(InspectionError) as raised:
        run_inspection(path, tmp_path)

    assert raised.value.code == ErrorCode.INVALID_IFC
    assert raised.value.status_code == 422


def test_memory_limit_stops_the_child(small_ifc, tmp_path, monkeypatch):
    # Pouca memória para sequer carregar o IfcOpenShell.
    monkeypatch.setattr(settings, "memory_limit_mb", 64)

    with pytest.raises(InspectionError) as raised:
        run_inspection(small_ifc, tmp_path)

    assert raised.value.code == ErrorCode.RESOURCE_LIMIT


def test_timeout_kills_the_child(small_ifc, tmp_path, monkeypatch):
    monkeypatch.setattr(settings, "timeout_seconds", 0.01)

    with pytest.raises(InspectionError) as raised:
        run_inspection(small_ifc, tmp_path)

    assert raised.value.code == ErrorCode.TIMEOUT


def test_child_does_not_receive_storage_credentials(tmp_path, monkeypatch):
    from app import sandbox

    monkeypatch.setenv("BIM_ENGINE_STORAGE_SECRET_KEY", "segredo")
    env = sandbox._child_env(tmp_path)

    assert "BIM_ENGINE_STORAGE_SECRET_KEY" not in env
    assert not any("SECRET" in name for name in env)
