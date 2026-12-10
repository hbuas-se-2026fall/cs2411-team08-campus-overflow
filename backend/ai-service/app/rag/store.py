"""向量存储端口与 Qdrant 适配器（course_id 命名空间隔离，防跨课程泄露）。"""
from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass

from app.rag.chunker import Chunk


@dataclass(frozen=True)
class StoredChunk:
    id: str
    course_id: int
    material_id: int
    payload: dict


class ChunkStore(ABC):
    @abstractmethod
    def upsert(self, course_id: int, material_id: int, chunks: list[Chunk], vectors: list[list[float]],
               chunk_ids: list[int | None] | None = None, material_version: int = 1,
               source_hash: str | None = None, valid_to: str | None = None) -> None:
        ...

    @abstractmethod
    def delete_by_material(self, course_id: int, material_id: int) -> None:
        ...

    @abstractmethod
    def search(self, course_id: int, vector: list[float], limit: int) -> list[StoredChunk]:
        ...


class QdrantChunkStore(ChunkStore):
    # 索引只在进程内首次见到的 collection 上确保一次：Qdrant Cloud 每次建索引都是一次网络往返，
    # 每次 run 都重建会让 5 次往返叠加到关键路径上，首尔节点一抖动就整条链失败。
    _index_ready: set[str] = set()

    def __init__(self, url: str, api_key: str | None, collection: str, vector_size: int):
        from qdrant_client import QdrantClient  # 延迟导入：P0/P1 单测无需装 qdrant
        from qdrant_client.models import Distance, VectorParams, PayloadSchemaType

        self.collection = collection
        # 云服务（Qdrant Cloud）用 URL + API Key；本地 docker api_key 传 None
        # timeout=30：跨境访问默认超时过短，正常一次往返就要 1~5 秒
        self.client = QdrantClient(url=url, api_key=api_key, timeout=30)
        if not self.client.collection_exists(collection):
            self.client.create_collection(
                collection_name=collection,
                vectors_config=VectorParams(size=vector_size, distance=Distance.COSINE),
            )
        if collection in self._index_ready:
            return
        # 过滤字段必须建 payload 索引（Cloud 对无索引的过滤直接 400），幂等可重复执行
        for field in ("course_id", "material_id", "material_version"):
            self.client.create_payload_index(
                collection_name=collection,
                field_name=field,
                field_schema=PayloadSchemaType.INTEGER,
            )
        self.client.create_payload_index(
            collection_name=collection,
            field_name="valid_to",
            field_schema=PayloadSchemaType.KEYWORD,
        )
        self._index_ready.add(collection)

    def _point_id(self, material_id: int, index: int) -> int:
        return material_id * 1_000_000 + index

    def upsert(self, course_id: int, material_id: int, chunks: list[Chunk], vectors: list[list[float]],
               chunk_ids: list[int | None] | None = None, material_version: int = 1,
               source_hash: str | None = None, valid_to: str | None = None) -> None:
        from qdrant_client.models import PointStruct

        # chunk_ids 为 MySQL ai_chunk 自增 ID（B09 打通）：写进 payload，检索引用时用它
        ids = chunk_ids if chunk_ids is not None else [None] * len(chunks)
        points = [
            PointStruct(
                id=self._point_id(material_id, c.index),
                vector=v,
                payload={
                    "course_id": course_id,
                    "material_id": material_id,
                    "material_version": material_version,
                    "source_hash": source_hash,
                    "valid_to": valid_to,
                    "chunk_index": c.index,
                    "chunk_id": ids[i],
                    "content": c.content,
                    "chapter": c.chapter,
                    "page_no": c.page_no,
                    "start_offset": c.start_offset,
                    "end_offset": c.end_offset,
                },
            )
            for i, (c, v) in enumerate(zip(chunks, vectors))
        ]
        self.client.upsert(collection_name=self.collection, points=points)

    def delete_by_material(self, course_id: int, material_id: int) -> None:
        from qdrant_client.models import Filter, FieldCondition, MatchValue

        self.client.delete(
            collection_name=self.collection,
            points_selector=Filter(must=[
                FieldCondition(key="course_id", match=MatchValue(value=course_id)),
                FieldCondition(key="material_id", match=MatchValue(value=material_id)),
            ]),
        )

    def search(self, course_id: int, vector: list[float], limit: int) -> list[StoredChunk]:
        from qdrant_client.models import Filter, FieldCondition, MatchValue, IsEmptyCondition, PayloadField

        # qdrant-client >=1.10 推荐 query_points（旧 client.search 已在 1.16+ 移除）
        # B10-1：失效版本的块不参与召回。IsEmpty 同时覆盖 valid_to 缺失（B09 存量点）/ null / 空数组，
        # 等价于“未失效”；已写入 valid_to 的点会被排除。
        response = self.client.query_points(
            collection_name=self.collection,
            query=vector,
            limit=limit,
            query_filter=Filter(must=[
                FieldCondition(key="course_id", match=MatchValue(value=course_id)),
                IsEmptyCondition(is_empty=PayloadField(key="valid_to")),
            ]),
        )
        return [
            StoredChunk(
                id=str(hit.id),
                course_id=hit.payload["course_id"],
                material_id=hit.payload["material_id"],
                payload=dict(hit.payload),
            )
            for hit in response.points
        ]
