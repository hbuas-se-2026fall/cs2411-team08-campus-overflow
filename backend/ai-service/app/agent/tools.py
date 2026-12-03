"""MCP 工具封装与 Java 内部回调（B09）。

MCP：连 Java SSE 端点，加载 4 个工具（3 只读 + 1 唯一写入口 submit_answer_draft）。
内部回调：推理失败/结构化拒答不走 MCP（工具集里没有失败通道），走内部 REST（E8 令牌守护）。
"""
from __future__ import annotations

from typing import Any

import httpx


class JavaMcpTools:
    """Java MCP Server 的客户端封装：按名字调用工具，返回文本或结构化内容。"""

    def __init__(self, sse_url: str, internal_token: str = ""):
        self._sse_url = sse_url
        # MCP SSE 端点受 Java InternalAuthFilter 令牌保护（与 /api/internal 同源）
        self._headers = {"X-Internal-Token": internal_token} if internal_token else {}
        self._by_name: dict[str, Any] | None = None

    async def _tools(self) -> dict[str, Any]:
        if self._by_name is None:
            from langchain_mcp_adapters.client import MultiServerMCPClient

            client = MultiServerMCPClient(
                {"java": {"transport": "sse", "url": self._sse_url, "headers": self._headers}}
            )
            tools = await client.get_tools()
            self._by_name = {t.name: t for t in tools}
        return self._by_name

    async def call(self, name: str, args: dict[str, Any]) -> Any:
        tools = await self._tools()
        tool = tools.get(name)
        if tool is None:
            raise RuntimeError(f"MCP 工具不存在：{name}（可用：{sorted(tools)}）")
        return await tool.ainvoke(args)

    # —— 3 个只读工具 ——
    async def find_course_materials(self, run_id: int, actor_id: int) -> Any:
        return await self.call("find_course_materials", {"runId": run_id, "actorId": actor_id})

    async def load_chunk(self, chunk_id: int, run_id: int, actor_id: int) -> Any:
        return await self.call("load_chunk", {"chunkId": chunk_id, "runId": run_id, "actorId": actor_id})

    async def find_endorsed_answers(self, question_id: int, run_id: int, actor_id: int) -> Any:
        return await self.call(
            "find_endorsed_answers",
            {"questionId": question_id, "runId": run_id, "actorId": actor_id},
        )

    # —— 唯一写入口 ——
    async def submit_answer_draft(self, run_id: int, actor_id: int, content: str,
                                  citations: list[int], evidence_chunk_ids: list[int],
                                  sufficient: bool) -> Any:
        return await self.call("submit_answer_draft", {
            "runId": run_id, "actorId": actor_id, "content": content,
            "citations": citations, "evidenceChunkIds": evidence_chunk_ids, "sufficient": sufficient,
        })


def report_failure(java_base_url: str, internal_token: str, run_id: int) -> None:
    """推理异常时回调 Java 置 FAILED（终态）。尽力而为：回调失败不影响原异常抛出。"""
    try:
        with httpx.Client() as client:
            client.post(f"{java_base_url}/api/internal/ai-runs/{run_id}/fail",
                        headers={"X-Internal-Token": internal_token}, timeout=5)
    except Exception:
        pass


def report_insufficient(java_base_url: str, internal_token: str, run_id: int) -> None:
    """结构化拒答：回调 Java 置 INSUFFICIENT_EVIDENCE（终态，不落草稿）。"""
    with httpx.Client() as client:
        resp = client.post(f"{java_base_url}/api/internal/ai-runs/{run_id}/insufficient",
                           headers={"X-Internal-Token": internal_token}, timeout=5)
        resp.raise_for_status()
