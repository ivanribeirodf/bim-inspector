from fastapi.testclient import TestClient

from app import __version__
from app.main import app

client = TestClient(app)


def test_health_returns_up_with_versions():
    response = client.get("/health")

    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    assert body["service"] == "bim-engine"
    assert body["version"] == __version__
    assert body["ifcopenshell_version"]
    assert body["python_version"]
