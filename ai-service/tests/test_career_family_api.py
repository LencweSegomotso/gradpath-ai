import pytest
from fastapi.testclient import TestClient

from app.career_family.model import FAMILY_NAMES, ModelLoadError
from app.main import app, create_app

FAMILY_ORDER = ["S", "T", "H", "I", "J", "K", "L"]


@pytest.fixture(scope="module")
def client():
    with TestClient(app) as test_client:
        yield test_client


def test_predict_returns_all_expected_fields(client):
    response = client.post(
        "/api/v1/career-family/predict",
        json={
            "text": (
                "Experienced backend developer building REST APIs in Python and "
                "Java, working with PostgreSQL and Docker."
            )
        },
    )
    assert response.status_code == 200
    body = response.json()

    assert set(body.keys()) == {"family_code", "family_name", "confidence", "probabilities"}
    assert body["family_code"] in FAMILY_ORDER
    assert body["family_name"] == FAMILY_NAMES[body["family_code"]]
    assert 0.0 <= body["confidence"] <= 1.0
    assert len(body["probabilities"]) == 7
    for entry in body["probabilities"]:
        assert set(entry.keys()) == {"family_code", "family_name", "probability"}
        assert entry["family_name"] == FAMILY_NAMES[entry["family_code"]]


def test_predict_probability_ordering_and_sum(client):
    response = client.post(
        "/api/v1/career-family/predict",
        json={
            "text": "Network engineer configuring Cisco routers and firewalls across enterprise sites."
        },
    )
    assert response.status_code == 200
    body = response.json()

    codes = [entry["family_code"] for entry in body["probabilities"]]
    assert codes == FAMILY_ORDER

    total = sum(entry["probability"] for entry in body["probabilities"])
    assert total == pytest.approx(1.0, abs=1e-6)

    max_probability = max(entry["probability"] for entry in body["probabilities"])
    assert body["confidence"] == pytest.approx(max_probability, abs=1e-9)


def test_predict_rejects_blank_text(client):
    response = client.post("/api/v1/career-family/predict", json={"text": "   "})
    assert response.status_code == 422


def test_predict_rejects_oversized_text(client):
    response = client.post("/api/v1/career-family/predict", json={"text": "a" * 20001})
    assert response.status_code == 422


def test_classifier_health_reports_loaded_without_leaking_path(client):
    response = client.get("/api/v1/career-family/health")
    assert response.status_code == 200
    body = response.json()

    assert body["classifier_loaded"] is True
    assert isinstance(body["model_version"], str)
    assert len(body["model_version"]) == 64
    assert "model_dir" not in body
    assert "path" not in body


def test_startup_fails_with_missing_model_artifacts(tmp_path):
    broken_app = create_app(model_dir=tmp_path / "missing")
    with pytest.raises(ModelLoadError), TestClient(broken_app):
        pass
