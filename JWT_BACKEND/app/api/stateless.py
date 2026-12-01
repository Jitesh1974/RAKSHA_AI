"""Stateless analysis endpoint for the Vercel deployment.

This temporary API deliberately does not import database-backed authentication,
event persistence, Neo4j, or Gmail integration. It is intended for the
Cloudflare-hosted llama.cpp model while those services are not deployed.
"""

from __future__ import annotations

import logging
import os
import secrets
import uuid

from fastapi import APIRouter, Header, HTTPException, status

from app.agents.workflow import workflow
from app.schemas.risk_report import RiskReport
from app.schemas.security_event import SecurityEvent
from app.services.analysis_control import AnalysisUnavailable, get_controller

logger = logging.getLogger(__name__)
router = APIRouter(prefix="/api/v1", tags=["Stateless Analysis"])


def _require_api_key(x_api_key: str | None) -> None:
    expected = os.getenv("API_ACCESS_KEY", "").strip()
    if not expected:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Stateless API authentication is not configured",
        )
    if not x_api_key or not secrets.compare_digest(x_api_key, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Invalid API key",
        )


@router.post("/analyze", response_model=RiskReport)
async def analyze_stateless_event(
    event: SecurityEvent,
    x_api_key: str | None = Header(default=None, alias="X-API-Key"),
) -> RiskReport:
    """Analyse one event without persisting it or requiring a database."""
    _require_api_key(x_api_key)
    request_id = uuid.uuid4().hex

    try:
        with get_controller().analysis_slot(request_id):
            result = await workflow.ainvoke({"event": event, "request_id": request_id})
    except AnalysisUnavailable as exc:
        logger.warning("stateless_analysis_unavailable request_id=%s", request_id)
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Analysis is temporarily unavailable",
        ) from exc
    except Exception as exc:
        logger.exception("stateless_analysis_failed request_id=%s", request_id)
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Analysis failed",
        ) from exc

    report = result.get("risk_report")
    if report is None:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Workflow did not produce a risk report",
        )
    return report if isinstance(report, RiskReport) else RiskReport.model_validate(report)
