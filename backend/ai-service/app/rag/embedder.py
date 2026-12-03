"""Embedding 端口与实现（B08 方案 D3/D13）。

主实现：阿里 DashScope text-embedding-v3；fallback：本地可选 / TF-IDF 兜底。
key 缺失或网络故障时自动降级，避免全瘫。所有实现返回等长向量（维度以首次成功为准）。
"""
from __future__ import annotations

from abc import ABC, abstractmethod
import math
import re
from collections import Counter


class Embedder(ABC):
    dimension: int

    @abstractmethod
    def embed(self, texts: list[str]) -> list[list[float]]:
        ...


class DashScopeEmbedder(Embedder):
    def __init__(self, api_key: str, model: str = "text-embedding-v3", dimension: int = 1024):
        self.api_key = api_key
        self.model = model
        self.dimension = dimension

    def embed(self, texts: list[str]) -> list[list[float]]:
        from dashscope import TextEmbedding  # 延迟导入：P0 骨架无此依赖也能启动

        vectors: list[list[float]] = []
        # text-embedding-v3 单次最多 10 条输入，超限整批报错（B09 联调修复），按 10 条分批
        for start in range(0, len(texts), 10):
            batch = texts[start:start + 10]
            resp = TextEmbedding.call(model=self.model, input=batch, api_key=self.api_key)
            if resp.status_code != 200:
                raise RuntimeError(f"DashScope embedding 失败：{resp.status_code} {resp.message}")
            items = sorted(resp.output["embeddings"], key=lambda e: e.get("text_index", 0))
            vectors.extend([float(x) for x in item["embedding"]] for item in items)
        self.dimension = len(vectors[0]) if vectors else self.dimension
        return vectors


class TfidfEmbedder(Embedder):
    """无外部依赖的确定性兜底：适合 keyword 匹配，不追求语义。"""
    def __init__(self, dimension: int = 256):
        self.dimension = dimension
        self._idf: Counter[str] = Counter()
        self._fitted = False

    def _tokens(self, text: str) -> list[str]:
        return re.findall(r"[\u4e00-\u9fff]{1,2}|[a-zA-Z0-9]+", text.lower())

    def _fit_idf(self, docs: list[str]) -> None:
        df: Counter[str] = Counter()
        for doc in docs:
            df.update(set(self._tokens(doc)))
        n = max(1, len(docs))
        self._idf = Counter({t: math.log((n + 1) / (c + 1)) + 1 for t, c in df.items()})
        self._fitted = True

    def embed(self, texts: list[str]) -> list[list[float]]:
        if not self._fitted:
            self._fit_idf(texts)
        out: list[list[float]] = []
        for text in texts:
            vec = [0.0] * self.dimension
            tf = Counter(self._tokens(text))
            for token, count in tf.items():
                idx = hash(token) % self.dimension
                vec[idx] += count * self._idf.get(token, 1.0)
            norm = math.sqrt(sum(x * x for x in vec)) or 1.0
            out.append([x / norm for x in vec])
        return out


class FallbackEmbedder(Embedder):
    """按 D13 的 fallback 链：主 embedding 失败则降级 TF-IDF。"""
    def __init__(self, primary: Embedder, fallback: Embedder):
        self.primary = primary
        self.fallback = fallback
        self.dimension = primary.dimension
        self.used_fallback = False

    def embed(self, texts: list[str]) -> list[list[float]]:
        if not self.used_fallback:
            try:
                vectors = self.primary.embed(texts)
                self.dimension = self.primary.dimension
                return vectors
            except Exception:
                self.used_fallback = True
        vectors = self.fallback.embed(texts)
        self.dimension = self.fallback.dimension
        return vectors
