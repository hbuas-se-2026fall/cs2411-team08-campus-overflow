"""健康检查端点（供 compose healthcheck 与联调使用）。"""
from __future__ import annotations

from fastapi import APIRouter

router = APIRouter(tags=["health"])


@router.get("/health")
async def health() -> dict[str, str]:
    return {"status": "ok", "service": "co-ai-service"}
