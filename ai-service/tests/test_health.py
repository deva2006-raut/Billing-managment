"""Tests for health endpoints, request headers, and error handling."""

from fastapi.testclient import TestClient
from app.main import create_app


client = TestClient(create_app())


def test_public_health_endpoint():
    response = client.get("/health")
    assert response.status_code == 200
    body = response.json()
    assert body["status"] == "UP"
    assert body["service"] == "smartbiz-ai-service"
    assert body["version"] == "0.1.0"
    assert "timestamp" in body
    assert "X-Request-Id" in response.headers


def test_internal_health_endpoint():
    response = client.get("/internal/v1/health")
    assert response.status_code == 200
    assert response.json()["status"] == "UP"


def test_unknown_route_returns_404():
    response = client.get("/non-existent-route")
    assert response.status_code == 404


def test_unhandled_exception_returns_rfc7807_problem():
    app = create_app()

    @app.get("/_test/boom")
    def boom():
        raise RuntimeError("boom")

    local_client = TestClient(app, raise_server_exceptions=False)
    response = local_client.get("/_test/boom")
    assert response.status_code == 500
    body = response.json()
    assert body["status"] == 500
    assert body["title"] == "Internal Server Error"
    assert body["detail"] == "An unexpected internal error occurred."
    assert body["instance"] == "/_test/boom"
