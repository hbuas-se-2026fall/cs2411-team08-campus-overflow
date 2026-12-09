"""QdrantChunkStore 过滤器单测：不连真实云端，锁定 B10-1 的 valid_to 未失效语义。

回归背景（B10-1 实机验证暴露）：曾误用 qdrant_client.models.IsNull（不存在，1.20 已改名），
且 IsNullCondition 不匹配“字段缺失”的 B09 存量点，会导致召回 0。正确语义用 IsEmptyCondition。
"""
from __future__ import annotations

from types import SimpleNamespace

import pytest

from app.rag.store import QdrantChunkStore


class FakeQdrantClient:
    def __init__(self, *args, **kwargs):
        self.query_filter = None

    def collection_exists(self, name):
        return True

    def create_payload_index(self, **kwargs):
        return None

    def query_points(self, **kwargs):
        self.query_filter = kwargs.get("query_filter")
        return SimpleNamespace(points=[])


def test_search_uses_is_empty_filter_for_valid_to(monkeypatch):
    import qdrant_client

    monkeypatch.setattr(qdrant_client, "QdrantClient", FakeQdrantClient)
    store = QdrantChunkStore("http://fake", None, "c", 8)
    store.search(1, [0.0] * 8, 5)

    must = store.client.query_filter.must
    keys = {getattr(cond, "key", None) or getattr(getattr(cond, "is_empty", None), "key", None)
            for cond in must}
    assert "course_id" in keys
    assert "valid_to" in keys
    empty_conds = [c for c in must if getattr(c, "is_empty", None) is not None]
    assert empty_conds, "valid_to 未失效判断必须用 IsEmptyCondition（兼容字段缺失的存量点）"
