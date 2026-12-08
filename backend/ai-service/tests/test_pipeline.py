"""入库 pipeline 单测：mock embedder 与 store，验证编排与 fallback 标记。"""
from __future__ import annotations

from app.rag.chunker import Chunk
from app.rag.embedder import Embedder, FallbackEmbedder, TfidfEmbedder
from app.rag.pipeline import IngestPipeline
from app.rag.store import ChunkStore, StoredChunk


class FakeEmbedder(Embedder):
    def __init__(self, dimension: int = 8, fail: bool = False):
        self.dimension = dimension
        self.fail = fail
        self.calls = 0

    def embed(self, texts: list[str]) -> list[list[float]]:
        self.calls += 1
        if self.fail:
            raise RuntimeError("boom")
        return [[1.0] + [0.0] * (self.dimension - 1) for _ in texts]


class FakeStore(ChunkStore):
    def __init__(self):
        self.upserted: list[tuple[int, int, list[Chunk]]] = []
        self.deleted: list[tuple[int, int]] = []

    def upsert(self, course_id, material_id, chunks, vectors, chunk_ids=None,
               material_version=1, source_hash=None, valid_to=None):
        assert len(chunks) == len(vectors)
        self.upserted.append((course_id, material_id, chunks, material_version, source_hash, valid_to))

    def delete_by_material(self, course_id, material_id):
        self.deleted.append((course_id, material_id))

    def search(self, course_id, vector, limit):
        return []


def _patch_parser(monkeypatch, markdown: str):
    monkeypatch.setattr("app.rag.pipeline.parser.validate_storage", lambda p, b: __import__("pathlib").Path(p))
    monkeypatch.setattr("app.rag.pipeline.parser.to_markdown", lambda path: markdown)


def test_pipeline_ingest_orders_delete_before_upsert(monkeypatch, tmp_path):
    _patch_parser(monkeypatch, "# 讲义\n\n数据结构知识点。")
    embedder = FakeEmbedder()
    store = FakeStore()
    pipeline = IngestPipeline(embedder, store, str(tmp_path))
    result = pipeline.ingest(5, 10, "fake.md")
    assert result.material_id == 5 and result.course_id == 10
    assert result.chunk_count >= 1
    assert store.deleted == [(10, 5)]
    assert store.upserted[0][:2] == (10, 5)
    assert store.upserted[0][3:] == (1, None, None)


def test_pipeline_passes_material_version_to_store(monkeypatch, tmp_path):
    _patch_parser(monkeypatch, "# 讲义\n\n数据结构知识点。")
    store = FakeStore()
    pipeline = IngestPipeline(FakeEmbedder(), store, str(tmp_path))
    pipeline.ingest(5, 10, "fake.md", material_version=2, source_hash="abc123")
    assert store.upserted[0][3] == 2
    assert store.upserted[0][4] == "abc123"


def test_fallback_embedder_switches_on_failure(monkeypatch):
    fb = FallbackEmbedder(FakeEmbedder(fail=True), TfidfEmbedder(dimension=16))
    vectors = fb.embed(["数据结构", "线性表"])
    assert fb.used_fallback is True
    assert len(vectors) == 2 and all(len(v) == 16 for v in vectors)


def test_fallback_embedder_primary_success():
    fb = FallbackEmbedder(FakeEmbedder(dimension=8), TfidfEmbedder())
    vectors = fb.embed(["a", "b"])
    assert fb.used_fallback is False
    assert all(len(v) == 8 for v in vectors)
