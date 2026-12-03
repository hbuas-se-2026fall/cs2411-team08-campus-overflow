"""P0 冒烟测试：服务能启动、健康检查与任务契约形状正确。"""
from __future__ import annotations

from fastapi.testclient import TestClient

from app.main import app

client = TestClient(app)


def test_health_ok():
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "ok"


def test_start_run_accepts_contract():
    resp = client.post("/ai-runs", json={
        "run_id": 1,
        "question_id": 10,
        "course_id": 20,
        "question_version": 1,
        "idempotency_key": "cmd-1",
    })
    assert resp.status_code == 200
    assert resp.json() == {"run_id": 1, "accepted": True}


def test_start_run_rejects_invalid():
    resp = client.post("/ai-runs", json={"run_id": 0})
    assert resp.status_code == 422
