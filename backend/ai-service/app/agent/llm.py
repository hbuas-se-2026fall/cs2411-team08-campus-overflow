"""DeepSeek LLM 工厂（OpenAI-compatible，经 langchain-openai）。D4 定案：真模型不做 mock。"""
from __future__ import annotations

from app.config import Settings


def make_llm(settings: Settings, temperature: float = 0.2, max_tokens: int = 1024):
    from langchain_openai import ChatOpenAI  # 延迟导入：单测无需装 langchain

    return ChatOpenAI(
        model=settings.deepseek_model,
        base_url=settings.deepseek_base_url,
        api_key=settings.deepseek_api_key,
        temperature=temperature,
        max_tokens=max_tokens,
        timeout=30,
    )
