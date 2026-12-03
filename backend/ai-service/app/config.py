"""配置：单一真相源为 .env（由 python-dotenv 加载），不读操作系统全局变量。"""
from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path

from dotenv import load_dotenv

# 载入与 config.py 同级的 ../.env（ai-service/.env）；override=True：.env 为单一真相源，
# 覆盖系统级同名变量（如外部注入的 HTTP_PROXY），保证代理/密钥以 .env 为准
load_dotenv(dotenv_path=Path(__file__).resolve().parent.parent / ".env", override=True)


def _required(name: str, default: str | None = None) -> str:
    value = os.getenv(name, default)
    if value is None or value == "":
        raise RuntimeError(f"缺少必需配置：{name}（请检查 ai-service/.env）")
    return value


@dataclass(frozen=True)
class Settings:
    dashscope_api_key: str
    dashscope_embed_model: str
    deepseek_api_key: str
    deepseek_base_url: str
    deepseek_model: str
    internal_token: str
    java_mcp_sse_url: str
    java_base_url: str
    qdrant_url: str
    qdrant_api_key: str | None
    qdrant_collection: str
    material_storage_path: str
    host: str
    port: int

    @classmethod
    def from_env(cls) -> "Settings":
        return cls(
            dashscope_api_key=_required("DASHSCOPE_API_KEY"),
            dashscope_embed_model=os.getenv("DASHSCOPE_EMBED_MODEL", "text-embedding-v3"),
            # B09 LLM 生成/证据判断用 DeepSeek（D4 定案：真模型，不做 mock）
            deepseek_api_key=_required("DEEPSEEK_API_KEY"),
            deepseek_base_url=os.getenv("DEEPSEEK_BASE_URL", "https://api.deepseek.com"),
            deepseek_model=os.getenv("DEEPSEEK_MODEL", "deepseek-chat"),
            internal_token=_required("CO_INTERNAL_TOKEN"),
            java_mcp_sse_url=os.getenv("JAVA_MCP_SSE_URL", "http://localhost:8080/sse"),
            java_base_url=os.getenv("JAVA_BASE_URL", "http://localhost:8080"),
            # Qdrant：云服务用完整 URL + API Key（如 https://xxx.aws.cloud.qdrant.io:6333）；
            # 本地 docker 可填 http://localhost:6333，API_KEY 留空
            qdrant_url=os.getenv("QDRANT_URL", "http://localhost:6333"),
            qdrant_api_key=os.getenv("QDRANT_API_KEY") or None,
            qdrant_collection=os.getenv("QDRANT_COLLECTION", "ai_chunks"),
            material_storage_path=os.getenv("MATERIAL_STORAGE_PATH", "/data/materials"),
            host=os.getenv("AI_SERVICE_HOST", "0.0.0.0"),
            port=int(os.getenv("AI_SERVICE_PORT", "8000")),
        )
