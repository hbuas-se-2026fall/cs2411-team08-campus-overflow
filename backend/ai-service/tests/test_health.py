"""P0 冒烟测试：服务能启动、健康检查与任务契约形状正确。"""
from __future__ import annotations

from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_ok():
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "ok"


def test_start_run_accepts_contract(monkeypatch):
    # 冒烟：只验契约与令牌，不外联——把组件构造替换为假编排
    class FakeCompiled:
        async def ainvoke(self, state):
            return {"outcome": "submitted"}

    monkeypatch.setattr("app.api.runs._build_components", lambda settings: FakeCompiled())
    resp = client.post("/ai-runs", headers={"X-Internal-Token": "dev-internal-token"}, json={
        "run_id": 1,
        "question_id": 10,
        "course_id": 20,
        "question_version": 1,
        "actor_id": 100,
        "question_title": "什么是需求分析",
    })
    assert resp.status_code == 202
    assert resp.json() == {"run_id": 1, "accepted": True}


def test_start_run_rejects_bad_token():
    resp = client.post("/ai-runs", headers={"X-Internal-Token": "wrong"}, json={
        "run_id": 1, "question_id": 10, "course_id": 20, "question_version": 1,
        "actor_id": 100, "question_title": "t",
    })
    assert resp.status_code == 403
