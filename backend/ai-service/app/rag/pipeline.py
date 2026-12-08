"""入库编排：解析 → 清洗 → 结构分块 → embedding → 写 Qdrant。

Java 是业务主脑：Python 处理完成后经内部回调把资料状态推进到 READY/FAILED。
本模块不直接写 Java 状态，由 api 层回调；保持关注点分离。
"""
from __future__ import annotations

from dataclasses import dataclass

from app.rag import parser
from app.rag.chunker import chunk_markdown
from app.rag.embedder import Embedder
from app.rag.store import ChunkStore


@dataclass(frozen=True)
class IngestResult:
    material_id: int
    course_id: int
    chunk_count: int
    used_fallback_embedding: bool


class IngestPipeline:
    def __init__(self, embedder: Embedder, store: ChunkStore, storage_base_dir: str,
                 chunk_sink=None, max_tokens: int = 400, overlap: int = 40):
        self.embedder = embedder
        self.store = store
        self.storage_base_dir = storage_base_dir
        # chunk_sink(course_id, material_id, chunks) -> list[int|None]：
        # B09 打通——分块先回调 Java 落 ai_chunk 拿自增 ID，再随 payload 写入 Qdrant
        self.chunk_sink = chunk_sink
        self.max_tokens = max_tokens
        self.overlap = overlap

    def ingest(self, material_id: int, course_id: int, storage_path: str,
               material_version: int = 1, source_hash: str | None = None) -> IngestResult:
        path = parser.validate_storage(storage_path, self.storage_base_dir)
        markdown = parser.to_markdown(path)
        chunks = chunk_markdown(markdown, max_tokens=self.max_tokens, overlap=self.overlap)
        if not chunks:
            raise parser.ParseError("没有可入库的内容块")
        if self.chunk_sink:
            try:
                chunk_ids = self.chunk_sink(course_id, material_id, chunks, material_version, source_hash)
            except TypeError:
                # 兼容 B09 旧签名 chunk_sink(course_id, material_id, chunks)
                chunk_ids = self.chunk_sink(course_id, material_id, chunks)
        else:
            chunk_ids = [None] * len(chunks)
        vectors = self.embedder.embed([c.content for c in chunks])
        # 新版本入库：先删旧块再写，保证原子可见（Java 侧发布时再切换有效版本）
        self.store.delete_by_material(course_id, material_id)
        self.store.upsert(course_id, material_id, chunks, vectors, chunk_ids=chunk_ids,
                          material_version=material_version, source_hash=source_hash, valid_to=None)
        used_fallback = getattr(self.embedder, "used_fallback", False)
        return IngestResult(material_id, course_id, len(chunks), used_fallback)
