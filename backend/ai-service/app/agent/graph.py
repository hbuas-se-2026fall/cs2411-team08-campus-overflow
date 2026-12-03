"""RAG 推理编排（B09，langgraph StateGraph）。

流程（分层反转：Python 只负责"怎么想"，能不能做由 Java 终审）：
  retrieve → judge_evidence ─(sufficient)→ generate → verify_citations → submit_draft
                          └─(insufficient)→ reject

纪律（E4/E5 + 风险节流）：
  - LLM 调用固定 2 次（判断 1 次 + 生成 1 次），不进 agent 自由循环；
  - 引用只允许来自检索候选 chunk_id（MySQL ai_chunk 自增 ID），verify 过滤幻觉引用；
  - 证据不足 → 结构化拒答（INSUFFICIENT_EVIDENCE 终态），绝不编造。
"""
from __future__ import annotations

import json
import logging
from typing import Any, TypedDict

from pydantic import BaseModel, Field

logger = logging.getLogger(__name__)


class RunState(TypedDict, total=False):
    # 入参（dispatch 契约）
    run_id: int
    question_id: int
    course_id: int
    actor_id: int
    question_title: str
    # 中间态
    candidates: list[dict]      # [{chunk_id, content, chapter, page_no}]
    endorsed: list[dict]        # 教师认证答案 [{id, content}]
    sufficient: bool
    reason: str
    content: str
    citations: list[int]
    # 终态标记：submitted / insufficient / failed
    outcome: str


class EvidenceJudgement(BaseModel):
    sufficient: bool = Field(description="证据是否足以回答问题")
    reason: str = Field(max_length=300, description="判断理由（拒答时给学生看）")


class DraftAnswer(BaseModel):
    content: str = Field(min_length=1, description="Markdown 答案正文，句末以 [chunk_id] 标注引用")
    citations: list[int] = Field(description="实际引用的 chunk_id 列表")


def build_graph(llm, embedder, store, mcp, java_base_url: str, internal_token: str,
                top_k: int = 8):
    """构建编译后的 StateGraph。依赖全部注入，便于单测 mock。"""
    from app.agent.tools import report_failure, report_insufficient
    from langgraph.graph import END, START, StateGraph

    def _evidence_block(candidates: list[dict]) -> str:
        lines = []
        for c in candidates:
            loc = f"第{c.get('page_no')}页" if c.get("page_no") else ""
            chapter = c.get("chapter") or ""
            lines.append(f"[chunk_id={c['chunk_id']}|{chapter}{loc}] {c['content']}")
        return "\n\n".join(lines)

    async def retrieve(state: RunState) -> dict:
        vectors = embedder.embed([state["question_title"]])
        hits = store.search(state["course_id"], vectors[0], top_k)
        candidates = [
            {
                "chunk_id": h.payload.get("chunk_id"),
                "content": h.payload.get("content", ""),
                "chapter": h.payload.get("chapter"),
                "page_no": h.payload.get("page_no"),
            }
            for h in hits
        ]
        # 旧数据（B08 早期入库无 chunk_id）不能作引用，直接丢弃
        candidates = [c for c in candidates if c["chunk_id"] is not None]
        endorsed: list[dict] = []
        try:
            refs = await mcp.find_endorsed_answers(state["question_id"], state["run_id"], state["actor_id"])
            endorsed = [{"id": r.get("id"), "content": r.get("body", "")} for r in refs]
        except Exception:
            endorsed = []  # 认证答案是补充证据，查询失败不阻断
        return {"candidates": candidates, "endorsed": endorsed}

    async def judge_evidence(state: RunState) -> dict:
        endorsed_text = "\n".join(f"- {e['content']}" for e in state["endorsed"])
        prompt = (
            "你是课程问答的证据审查员。判断以下证据是否足以回答问题。\n"
            f"问题：{state['question_title']}\n\n"
            f"课程资料证据：\n{_evidence_block(state['candidates']) or '（无）'}\n\n"
            f"教师认证答案（补充）：\n{endorsed_text or '（无）'}\n\n"
            "证据充分指：能依据证据给出有依据的回答（不是靠常识编造）。"
        )
        judgement = await llm.with_structured_output(EvidenceJudgement).ainvoke(prompt)
        return {"sufficient": bool(judgement.sufficient), "reason": judgement.reason}

    def route(state: RunState) -> str:
        return "generate" if state["sufficient"] else "reject"

    async def generate(state: RunState) -> dict:
        endorsed_text = "\n".join(f"- {e['content']}" for e in state["endorsed"])
        allowed = [c["chunk_id"] for c in state["candidates"]]
        prompt = (
            "你是课程助教，只依据给定证据回答问题，不编造。\n"
            f"问题：{state['question_title']}\n\n"
            f"证据：\n{_evidence_block(state['candidates']) or '（无）'}\n\n"
            f"教师认证答案（补充参考）：\n{endorsed_text or '（无）'}\n\n"
            f"要求：Markdown 正文，依据句末标注引用 [chunk_id]；"
            f"citations 只能从这些 ID 中选：{allowed}。用中文回答。"
        )
        draft = await llm.with_structured_output(DraftAnswer).ainvoke(prompt)
        return {"content": draft.content, "citations": list(draft.citations)}

    async def verify_citations(state: RunState) -> dict:
        allowed = {c["chunk_id"] for c in state["candidates"]}
        valid = [c for c in state["citations"] if c in allowed]
        if not valid:
            # 全部引用都是幻觉 → 视为失败（Java 侧终审也会拒绝，这里先拦）
            report_failure(java_base_url, internal_token, state["run_id"])
            return {"outcome": "failed"}
        return {"citations": valid}

    async def submit_draft(state: RunState) -> dict:
        evidence_ids = [c["chunk_id"] for c in state["candidates"]]
        await mcp.submit_answer_draft(state["run_id"], state["actor_id"], state["content"],
                                      state["citations"], evidence_ids, True)
        return {"outcome": "submitted"}

    async def reject(state: RunState) -> dict:
        report_insufficient(java_base_url, internal_token, state["run_id"])
        return {"outcome": "insufficient"}

    graph = StateGraph(RunState)
    graph.add_node("retrieve", retrieve)
    graph.add_node("judge_evidence", judge_evidence)
    graph.add_node("generate", generate)
    graph.add_node("verify_citations", verify_citations)
    graph.add_node("submit_draft", submit_draft)
    graph.add_node("reject", reject)

    graph.add_edge(START, "retrieve")
    graph.add_edge("retrieve", "judge_evidence")
    graph.add_conditional_edges("judge_evidence", route, {"generate": "generate", "reject": "reject"})
    graph.add_edge("generate", "verify_citations")
    graph.add_conditional_edges("verify_citations",
                                lambda s: "submit" if s.get("outcome") != "failed" else "done",
                                {"submit": "submit_draft", "done": END})
    graph.add_edge("submit_draft", END)
    graph.add_edge("reject", END)
    return graph.compile()


async def execute(compiled, state: RunState, java_base_url: str, internal_token: str) -> str:
    """执行推理并兜底异常：任何未捕获异常都回调 Java 置 FAILED，返回终态标记。"""
    from app.agent.tools import report_failure

    try:
        result = await compiled.ainvoke(state)
        return result.get("outcome", "failed")
    except Exception:
        logger.exception("AI 推理失败，回调 FAILED：run_id=%s", state["run_id"])
        report_failure(java_base_url, internal_token, state["run_id"])
        return "failed"
