import hashlib
import uuid

import boto3
import pytest
from fastapi.testclient import TestClient
from moto import mock_aws

from app import __version__, storage
from app.config import settings
from app.main import app

client = TestClient(app)


def model_key() -> str:
    return f"projects/{uuid.uuid4()}/models/{uuid.uuid4()}.ifc"


@pytest.fixture
def bucket(monkeypatch):
    """Bucket S3 simulado pelo moto no lugar do RustFS."""
    monkeypatch.setattr(settings, "storage_url", None)
    storage._client.cache_clear()
    with mock_aws():
        s3 = boto3.client("s3", region_name="us-east-1")
        s3.create_bucket(Bucket=settings.storage_bucket)
        yield s3
    storage._client.cache_clear()


def test_inspects_model_from_storage(bucket, small_ifc):
    key = model_key()
    content = small_ifc.read_bytes()
    bucket.put_object(Bucket=settings.storage_bucket, Key=key, Body=content)

    response = client.post(
        "/v1/inspections",
        json={"storage_key": key, "sha256": hashlib.sha256(content).hexdigest()},
    )

    assert response.status_code == 200, response.text
    body = response.json()
    assert body["engine_version"] == __version__
    assert body["ifcopenshell_version"]
    assert body["file_size_bytes"] == len(content)
    assert body["duration_ms"] >= 0
    metadata = body["metadata"]
    assert metadata["schema"] == "IFC4"
    assert metadata["applications"][0]["name"] == "Ferramenta Exemplo"
    assert metadata["product_counts"]["IfcWall"] == 3


def test_missing_object_returns_404(bucket):
    response = client.post("/v1/inspections", json={"storage_key": model_key()})

    assert response.status_code == 404
    assert response.json()["code"] == "MODEL_NOT_FOUND"
    assert response.json()["engine_version"] == __version__


def test_rejects_keys_outside_the_models_prefix(bucket):
    for key in ("../etc/passwd", "outro/arquivo.ifc", f"projects/{uuid.uuid4()}/models/x.ifc"):
        response = client.post("/v1/inspections", json={"storage_key": key})
        assert response.status_code == 400, key
        assert response.json()["code"] == "INVALID_REQUEST"


def test_checksum_mismatch_returns_422(bucket, small_ifc):
    key = model_key()
    bucket.put_object(Bucket=settings.storage_bucket, Key=key, Body=small_ifc.read_bytes())

    response = client.post("/v1/inspections", json={"storage_key": key, "sha256": "0" * 64})

    assert response.status_code == 422
    assert response.json()["code"] == "CHECKSUM_MISMATCH"


def test_file_above_limit_returns_413(bucket, monkeypatch):
    monkeypatch.setattr(settings, "max_file_size_mb", 1)
    key = model_key()
    bucket.put_object(Bucket=settings.storage_bucket, Key=key, Body=b"x" * (1024 * 1024 + 1))

    response = client.post("/v1/inspections", json={"storage_key": key})

    assert response.status_code == 413
    assert response.json()["code"] == "FILE_TOO_LARGE"


def test_invalid_ifc_returns_422(bucket):
    key = model_key()
    bucket.put_object(Bucket=settings.storage_bucket, Key=key, Body=b"ISO-10303-21;\nlixo\n")

    response = client.post("/v1/inspections", json={"storage_key": key})

    assert response.status_code == 422
    assert response.json()["code"] == "INVALID_IFC"


def test_storage_unavailable_returns_503(monkeypatch):
    monkeypatch.setattr(settings, "storage_url", "http://127.0.0.1:9")
    storage._client.cache_clear()
    try:
        response = client.post("/v1/inspections", json={"storage_key": model_key()})
    finally:
        storage._client.cache_clear()

    assert response.status_code == 503
    assert response.json()["code"] == "STORAGE_UNAVAILABLE"


def test_temporary_files_are_removed(bucket, small_ifc, tmp_path, monkeypatch):
    monkeypatch.setattr(settings, "work_dir", str(tmp_path))
    key = model_key()
    bucket.put_object(Bucket=settings.storage_bucket, Key=key, Body=small_ifc.read_bytes())

    assert client.post("/v1/inspections", json={"storage_key": key}).status_code == 200
    assert list(tmp_path.iterdir()) == []


def test_busy_when_all_slots_are_taken(monkeypatch):
    from app import main

    monkeypatch.setattr(settings, "queue_timeout_seconds", 0)
    acquired = 0
    while main._slots.acquire(blocking=False):
        acquired += 1
    try:
        response = client.post("/v1/inspections", json={"storage_key": model_key()})
    finally:
        for _ in range(acquired):
            main._slots.release()

    assert response.status_code == 503
    assert response.json()["code"] == "BUSY"


