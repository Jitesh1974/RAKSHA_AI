import os

from fastapi.testclient import TestClient

os.environ.setdefault("API_ACCESS_KEY", "test-stateless-api-key")
os.environ.setdefault("MAX_CONCURRENT_ANALYSES", "1")
os.environ.setdefault("MAX_CONCURRENT_LLM_REQUESTS", "1")

from app.api import stateless  # noqa: E402
from app.llm.llama_cpp import workers_ai_settings  # noqa: E402
from app.vercel import app  # noqa: E402


class FakeWorkflow:
    async def ainvoke(self, state):
        return {
            "risk_report": {
                "risk_score": 10,
                "risk_level": "low",
                "scam_category": "none",
                "explanation": "No suspicious indicators detected.",
                "recommended_action": "No action needed.",
                "evidence": [],
            }
        }


client = TestClient(app)


def _event() -> dict[str, str]:
    return {
        "event_id": "event-123456",
        "source_app": "com.whatsapp",
        "message_text": "hello",
        "timestamp": "2026-12-01T00:00:00Z",
    }


def test_stateless_analysis_requires_api_key():
    response = client.post("/api/v1/analyze", json=_event())
    assert response.status_code == 401


def test_stateless_analysis_returns_workflow_result(monkeypatch):
    monkeypatch.setattr(stateless, "workflow", FakeWorkflow())

    response = client.post(
        "/api/v1/analyze",
        json=_event(),
        headers={"X-API-Key": "test-stateless-api-key"},
    )

    assert response.status_code == 200
    assert response.json()["risk_level"] == "low"


def test_workers_ai_uses_configurable_openai_compatible_url(monkeypatch):
    monkeypatch.setenv("CLOUDFLARE_ACCOUNT_ID", "account-123")
    monkeypatch.setenv("CLOUDFLARE_API_TOKEN", "token-123")
    monkeypatch.setenv("CLOUDFLARE_MODEL", "@cf/qwen/qwen3.8-27b")

    settings = workers_ai_settings()

    assert settings.base_url.endswith("/accounts/account-123/ai/v1")
    assert settings.model == "@cf/qwen/qwen3.8-27b"
