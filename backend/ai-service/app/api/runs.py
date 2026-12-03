"""AI 任务入口（P0 占位）。

P2 将实现：Java 经此 REST 端点发起一次推理任务，langgraph 编排检索→证据判断→生成→引用校验，
结束经唯一写入口 submit_answer_draft（MCP）回写 Java 终审。此处先给出契约形状。
"""
from __future__ import annotations

from pydantic import BaseModel, Field

from fastapi import APIRouter

router = APIRouter(prefix="/ai-runs", tags=["ai-runs"])


class RunRequest(BaseModel):
    run_id: int = Field(gt=0, description="Java 侧创建的 AI 任务 ID（真相源在 Java）")
    question_id: int = Field(gt=0)
    course_id: int = Field(gt=0)
    question_version: int = Field(gt=0)
    idempotency_key: str = Field(min_length=1)


class RunAccepted(BaseModel):
    run_id: int
    accepted: bool = True


@router.post("", response_model=RunAccepted)
async def start_run(req: RunRequest) -> RunAccepted:
    # P2 实现：创建 langgraph 任务并异步执行。P0 仅回执。
    return RunAccepted(run_id=req.run_id)
