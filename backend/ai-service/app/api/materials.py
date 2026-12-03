"""资料入库处理端点（供 Java 内部调用）。

Java 注册资料元数据后经内部令牌调用本端点触发解析入库；
处理成功后本服务经 Java 的 /api/internal/materials/{id}/ready|failed 回调状态真相源。
"""
from __future__ import annotations

import httpx
from fastapi import APIRouter, Depends, Header, HTTPException
from pydantic import BaseModel, Field

from app.config import Settings
from app.rag.embedder import DashScopeEmbedder, FallbackEmbedder, TfidfEmbedder
from app.rag.pipeline import IngestPipeline
from app.rag.store import QdrantChunkStore
from app.schemas import CamelModel

router = APIRouter(prefix="/internal/materials", tags=["materials"])


class IngestRequest(CamelModel):
    material_id: int = Field(gt=0)
    course_id: int = Field(gt=0)
    storage_path: str = Field(min_length=1)


def get_settings() -> Settings:
    return Settings.from_env()


def _pipeline(settings: Settings) -> IngestPipeline:
    primary = DashScopeEmbedder(settings.dashscope_api_key, settings.dashscope_embed_model)
    embedder = FallbackEmbedder(primary, TfidfEmbedder())
    store = QdrantChunkStore(settings.qdrant_url, settings.qdrant_api_key,
                             settings.qdrant_collection, primary.dimension)

    def chunk_sink(course_id: int, material_id: int, chunks) -> list[int | None]:
        # B09：分块先登记到 Java（ai_chunk 真相源），拿自增 ID 随 payload 写 Qdrant
        with httpx.Client() as client:
            resp = client.post(
                f"{settings.java_base_url}/api/internal/materials/{material_id}/chunks",
                headers={"X-Internal-Token": settings.internal_token},
                json=[{
                    "index": c.index, "content": c.content, "chapter": c.chapter,
                    "pageNo": c.page_no, "startOffset": c.start_offset,
                    "endOffset": c.end_offset, "tokenCount": c.token_count,
                } for c in chunks],
                timeout=15,
            )
            resp.raise_for_status()
            return list(resp.json())

    return IngestPipeline(embedder, store, settings.material_storage_path, chunk_sink=chunk_sink)


def _verify_internal(x_internal_token: str | None, settings: Settings) -> None:
    if x_internal_token != settings.internal_token:
        raise HTTPException(status_code=403, detail="内部令牌无效")


@router.post("/ingest")
async def ingest(req: IngestRequest,
                 x_internal_token: str | None = Header(default=None),
                 settings: Settings = Depends(get_settings)) -> dict:
    _verify_internal(x_internal_token, settings)
    pipeline = _pipeline(settings)
    try:
        result = pipeline.ingest(req.material_id, req.course_id, req.storage_path)
    except Exception as exc:  # 解析/入库失败 → 回调 failed，让 Java 状态机进入 FAILED（可重试）
        with httpx.Client() as client:
            client.post(
                f"{settings.java_base_url}/api/internal/materials/{req.material_id}/failed",
                headers={"X-Internal-Token": settings.internal_token},
                timeout=5,
            )
        return {"accepted": True, "status": "failed", "error": str(exc)}

    with httpx.Client() as client:
        client.post(
            f"{settings.java_base_url}/api/internal/materials/{req.material_id}/ready",
            headers={"X-Internal-Token": settings.internal_token},
            timeout=5,
        )
    return {"accepted": True, "status": "ready", "chunk_count": result.chunk_count,
            "used_fallback_embedding": result.used_fallback_embedding}
