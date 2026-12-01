"""Database-free Vercel entrypoint for RAKSHA AI."""

from __future__ import annotations

import asyncio

from fastapi import FastAPI, HTTPException, status

from app.api.stateless import router as stateless_router
from app.llm.llama_cpp import check_health as check_llama_health

app = FastAPI(
    title="RAKSHA AI Stateless API",
    description="Temporary Vercel gateway for Cloudflare-published llama.cpp inference.",
    version="1.0.0",
)
app.include_router(stateless_router)


@app.get("/health/live", tags=["Health"])
async def health_live() -> dict[str, str]:
    return {"status": "alive"}


@app.get("/health/ready", tags=["Health"])
async def health_ready() -> dict[str, object]:
    llm = await asyncio.to_thread(check_llama_health)
    if llm.get("status") != "ok":
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={"status": "unavailable", "llm": llm},
        )
    return {"status": "ready", "llm": llm}


@app.get("/health/llm", tags=["Health"])
async def health_llm() -> dict[str, object]:
    return await asyncio.to_thread(check_llama_health)
