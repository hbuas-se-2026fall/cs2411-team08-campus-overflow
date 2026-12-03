"""B09 agent 编排测试：证据判断/拒答分支/幻觉引用过滤/异常兜底。LLM 全 mock，不烧 key。"""
from __future__ import annotations

import asyncio

import pytest

from app.agent import graph as graph_mod
from app.agent import tools as tools_mod
from app.agent.graph import RunState, build_graph, execute
from app.rag.store import StoredChunk


class FakeStructured:
    def __init__(self, value):
        self.value = value

    async def ainvoke(self, prompt):
        return self.value


class FakeLlm:
    def __init__(self, judgement, draft):
        self._judgement = judgement
        self._draft = draft

    def with_structured_output(self, model):
        from app.agent.graph import DraftAnswer, EvidenceJudgement
        if model is EvidenceJudgement:
            return FakeStructured(self._judgement)
        assert model is DraftAnswer
        return FakeStructured(self._draft)


class FakeEmbedder:
    def embed(self, texts):
        return [[0.1] * 8 for _ in texts]


class FakeStore:
    def __init__(self, hits):
        self.hits = hits
        self.searched_with = None

    def search(self, course_id, vector, limit):
        self.searched_with = course_id
        return self.hits


class FakeMcp:
    def __init__(self):
        self.submitted = []
        self.endorsed = []

    async def find_endorsed_answers(self, question_id, run_id, actor_id):
        return self.endorsed

    async def submit_answer_draft(self, run_id, actor_id, content, citations, evidence, sufficient):
        self.submitted.append((run_id, actor_id, content, citations, evidence, sufficient))
        return {"accepted": True}


def _hit(chunk_id, content):
    return StoredChunk(id=str(chunk_id), course_id=20, material_id=1,
                       payload={"chunk_id": chunk_id, "content": content,
                                "chapter": "第一章", "page_no": 1})


BASE = {"run_id": 5, "question_id": 10, "course_id": 20, "actor_id": 100,
        "question_title": "什么是需求分析"}


def _run_graph(mcp, store, llm, monkeypatch, insufficient_calls, failure_calls):
    monkeypatch.setattr(tools_mod, "report_insufficient",
                        lambda base, token, run_id: insufficient_calls.append(run_id))
    monkeypatch.setattr(tools_mod, "report_failure",
                        lambda base, token, run_id: failure_calls.append(run_id))
    compiled = build_graph(llm, FakeEmbedder(), store, mcp, "http://java", "tok")
    state: RunState = dict(BASE)
    return asyncio.run(graph_mod.execute(compiled, state, "http://java", "tok"))


def test_sufficient_path_submits_draft_with_valid_citations(monkeypatch):
    mcp = FakeMcp()
    store = FakeStore([_hit(1, "需求分析是软件工程第一步"), _hit(2, "确定功能边界")])
    from app.agent.graph import DraftAnswer, EvidenceJudgement
    llm = FakeLlm(EvidenceJudgement(sufficient=True, reason="证据充分"),
                  DraftAnswer(content="需求分析是第一步[1]，确定边界[2]", citations=[1, 2]))
    insufficient, failures = [], []
    outcome = _run_graph(mcp, store, llm, monkeypatch, insufficient, failures)

    assert outcome == "submitted"
    assert len(mcp.submitted) == 1
    run_id, actor_id, content, citations, evidence, sufficient = mcp.submitted[0]
    assert (run_id, actor_id, sufficient) == (5, 100, True)
    assert citations == [1, 2]
    assert evidence == [1, 2]
    assert insufficient == [] and failures == []


def test_hallucinated_citation_filtered_but_valid_kept(monkeypatch):
    # LLM 幻觉引用 chunk 99（不在候选集）→ verify 过滤，有效引用 1 保留并提交
    mcp = FakeMcp()
    store = FakeStore([_hit(1, "真实证据")])
    from app.agent.graph import DraftAnswer, EvidenceJudgement
    llm = FakeLlm(EvidenceJudgement(sufficient=True, reason="ok"),
                  DraftAnswer(content="答案[1][99]", citations=[1, 99]))
    insufficient, failures = [], []
    outcome = _run_graph(mcp, store, llm, monkeypatch, insufficient, failures)

    assert outcome == "submitted"
    assert mcp.submitted[0][3] == [1]  # citations 过滤后只剩 1


def test_all_hallucinated_citations_lead_to_failed(monkeypatch):
    mcp = FakeMcp()
    store = FakeStore([_hit(1, "真实证据")])
    from app.agent.graph import DraftAnswer, EvidenceJudgement
    llm = FakeLlm(EvidenceJudgement(sufficient=True, reason="ok"),
                  DraftAnswer(content="答案[99]", citations=[99]))
    insufficient, failures = [], []
    outcome = _run_graph(mcp, store, llm, monkeypatch, insufficient, failures)

    assert outcome == "failed"
    assert mcp.submitted == [] and failures == [5]


def test_insufficient_evidence_rejects_without_draft(monkeypatch):
    mcp = FakeMcp()
    store = FakeStore([_hit(1, "无关内容")])
    from app.agent.graph import EvidenceJudgement
    llm = FakeLlm(EvidenceJudgement(sufficient=False, reason="证据与问题无关"), None)
    insufficient, failures = [], []
    outcome = _run_graph(mcp, store, llm, monkeypatch, insufficient, failures)

    assert outcome == "insufficient"
    assert insufficient == [5] and failures == [] and mcp.submitted == []


def test_exception_bubbles_to_failed(monkeypatch):
    class BoomStore(FakeStore):
        def search(self, course_id, vector, limit):
            raise RuntimeError("qdrant down")

    mcp = FakeMcp()
    store = BoomStore([])
    from app.agent.graph import EvidenceJudgement
    llm = FakeLlm(EvidenceJudgement(sufficient=True, reason="ok"), None)
    insufficient, failures = [], []
    outcome = _run_graph(mcp, store, llm, monkeypatch, insufficient, failures)

    assert outcome == "failed"
    assert failures == [5] and mcp.submitted == []
