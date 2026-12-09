"""P0 冒烟测试：服务能启动、健康检查与任务契约形状正确。"""
from __future__ import annotations

import pytest
from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


@pytest.fixture(autouse=True)
def test_settings(monkeypatch):
    monkeypatch.setenv("DASHSCOPE_API_KEY", "unused-test-key")
    monkeypatch.setenv("DEEPSEEK_API_KEY", "unused-test-key")
    monkeypatch.setenv("CO_INTERNAL_TOKEN", "dev-internal-token")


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


def test_start_run_reports_component_initialization_failure(monkeypatch):
    failures = []

    def fail_to_build(settings):
        raise RuntimeError("provider initialization failed")

    monkeypatch.setattr("app.api.runs._build_components", fail_to_build)
    monkeypatch.setattr("app.api.runs.report_failure",
                        lambda base, token, run_id: failures.append((token, run_id)))
    response = client.post("/ai-runs", headers={"X-Internal-Token": "dev-internal-token"}, json={
        "run_id": 123,
        "question_id": 10,
        "course_id": 20,
        "question_version": 1,
        "actor_id": 100,
        "question_title": "什么是需求分析",
    })

    assert response.status_code == 202
    assert failures == [("dev-internal-token", 123)]
