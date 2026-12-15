"""资料入库处理端点（供 Java 内部调用）。

Java 注册资料元数据后经内部令牌调用本端点触发解析入库；
处理成功后本服务经 Java 的 /api/internal/materials/{id}/ready|failed 回调状态真相源。
"""
from __future__ import annotations

import hashlib
import uuid
from pathlib import Path

import httpx
from fastapi import APIRouter, Depends, File, Header, HTTPException, UploadFile
from pydantic import Field

from app.config import Settings
from app.rag.embedder import DashScopeEmbedder, FallbackEmbedder, TfidfEmbedder
from app.rag.parser import ALLOWED_SUFFIXES, MAX_BYTES
from app.rag.pipeline import IngestPipeline
from app.rag.store import QdrantChunkStore
from app.schemas import CamelModel

router = APIRouter(prefix="/internal/materials", tags=["materials"])


class IngestRequest(CamelModel):
    material_id: int = Field(gt=0)
    course_id: int = Field(gt=0)
    storage_path: str = Field(min_length=1)
    material_version: int = Field(default=1, gt=0)
    source_hash: str | None = None


def get_settings() -> Settings:
    return Settings.from_env()


def _pipeline(settings: Settings) -> IngestPipeline:
    primary = DashScopeEmbedder(settings.dashscope_api_key, settings.dashscope_embed_model)
    embedder = FallbackEmbedder(primary, TfidfEmbedder())
    store = QdrantChunkStore(settings.qdrant_url, settings.qdrant_api_key,
                             settings.qdrant_collection, primary.dimension)

    def chunk_sink(course_id: int, material_id: int, chunks, material_version: int = 1,
                   source_hash: str | None = None) -> list[int | None]:
        # B09/B10-1：分块先登记到 Java（ai_chunk 真相源），拿自增 ID 随 payload 写 Qdrant
        with httpx.Client() as client:
            resp = client.post(
                f"{settings.java_base_url}/api/internal/materials/{material_id}/chunks",
                headers={"X-Internal-Token": settings.internal_token},
                json=[{
                    "index": c.index, "content": c.content, "chapter": c.chapter,
                    "pageNo": c.page_no, "startOffset": c.start_offset,
                    "endOffset": c.end_offset, "tokenCount": c.token_count,
                    "materialVersion": material_version, "sourceHash": source_hash,
                    "courseId": course_id,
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
        result = pipeline.ingest(req.material_id, req.course_id, req.storage_path,
                                 material_version=req.material_version, source_hash=req.source_hash)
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


class StoredFileView(CamelModel):
    storage_path: str
    source_hash: str
    content_type: str


@router.post("/files")
async def store_file(
    file: UploadFile = File(...),
    x_internal_token: str | None = Header(default=None),
    settings: Settings = Depends(get_settings),
) -> StoredFileView:
    """教师端资料上传：把浏览器文件写入受控存储目录，返回受控文件名与内容摘要。

    只信任后缀白名单与字节数上限（与 parser.py 的入库校验一致），文件名由服务端生成，
    杜绝路径穿越；Java 侧拿到 storage_path 后注册资料元数据并派发 ingest。
    """
    _verify_internal(x_internal_token, settings)
    suffix = Path(file.filename or "").suffix.lower()
    if suffix not in ALLOWED_SUFFIXES:
        raise HTTPException(status_code=415, detail=f"不支持的资料类型：{suffix or '(无扩展名)'}")
    content = await file.read(MAX_BYTES + 1)
    if not content:
        raise HTTPException(status_code=400, detail="资料文件为空")
    if len(content) > MAX_BYTES:
        raise HTTPException(status_code=413, detail="资料文件超过 20MB 上限")

    base = Path(settings.material_storage_path).resolve()
    base.mkdir(parents=True, exist_ok=True)
    storage_name = f"{uuid.uuid4().hex}{suffix}"
    (base / storage_name).write_bytes(content)

    content_type = {
        ".md": "text/markdown",
        ".markdown": "text/markdown",
        ".txt": "text/plain",
        ".pdf": "application/pdf",
        ".doc": "application/msword",
        ".docx": "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    }.get(suffix, "application/octet-stream")
    return StoredFileView(storage_path=storage_name,
                          source_hash=hashlib.sha256(content).hexdigest(),
                          content_type=content_type)


class DisposeRequest(CamelModel):
    course_id: int = Field(gt=0)


@router.post("/{material_id}/dispose")
async def dispose(material_id: int, req: DisposeRequest,
                  x_internal_token: str | None = Header(default=None),
                  settings: Settings = Depends(get_settings)) -> dict:
    """B10-1：资料停用/删除时按 material_id 清理 Qdrant 向量，防孤儿点。"""
    _verify_internal(x_internal_token, settings)
    store = QdrantChunkStore(settings.qdrant_url, settings.qdrant_api_key,
                             settings.qdrant_collection, 1024)
    store.delete_by_material(req.course_id, material_id)
    return {"accepted": True, "deleted": True}
