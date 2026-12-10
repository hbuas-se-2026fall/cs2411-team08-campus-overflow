"""AI 任务入口（B09 真实实现）。

Java（业务主脑）经内部令牌调用本端点发起一次推理；本服务异步执行 langgraph 编排
（检索 → 证据判断 → 生成/拒答），结果经 MCP 唯一写入口 submit_answer_draft 回写 Java 终审，
失败/拒答经内部 REST 回调。受理即返回 202，推理不阻塞 HTTP。
"""
from __future__ import annotations

import asyncio
import logging

from pydantic import BaseModel, Field

from fastapi import APIRouter, BackgroundTasks, Depends, Header, HTTPException

from app.agent.graph import RunState, build_graph, execute
from app.agent.llm import make_llm
from app.agent.tools import JavaMcpTools, report_failure
from app.config import Settings
from app.rag.embedder import DashScopeEmbedder, FallbackEmbedder, TfidfEmbedder
from app.rag.store import QdrantChunkStore
from app.schemas import CamelModel

router = APIRouter(prefix="/ai-runs", tags=["ai-runs"])
logger = logging.getLogger(__name__)


class RunRequest(CamelModel):
    run_id: int = Field(gt=0, description="Java 侧创建的 AI 任务 ID（真相源在 Java）")
    question_id: int = Field(gt=0)
    course_id: int = Field(gt=0)
    question_version: int = Field(ge=0)
    actor_id: int = Field(gt=0, description="任务请求者（MCP 工具 actor 校验用）")
    question_title: str = Field(min_length=1, description="问题标题（检索 query 与生成上下文）")


class RunAccepted(BaseModel):
    run_id: int
    accepted: bool = True


def get_settings() -> Settings:
    return Settings.from_env()


def _verify_internal(x_internal_token: str | None, settings: Settings) -> None:
    if x_internal_token != settings.internal_token:
        raise HTTPException(status_code=403, detail="内部令牌无效")


def _build_components(settings: Settings):
    primary = DashScopeEmbedder(settings.dashscope_api_key, settings.dashscope_embed_model)
    embedder = FallbackEmbedder(primary, TfidfEmbedder())
    store = QdrantChunkStore(settings.qdrant_url, settings.qdrant_api_key,
                             settings.qdrant_collection, primary.dimension)
    llm = make_llm(settings)
    mcp = JavaMcpTools(settings.java_mcp_sse_url, settings.internal_token)
    return build_graph(llm, embedder, store, mcp, settings.java_base_url, settings.internal_token)


@router.post("", response_model=RunAccepted, status_code=202)
async def start_run(req: RunRequest, background: BackgroundTasks,
                    x_internal_token: str | None = Header(default=None),
                    settings: Settings = Depends(get_settings)) -> RunAccepted:
    _verify_internal(x_internal_token, settings)

    state: RunState = {
        "run_id": req.run_id,
        "question_id": req.question_id,
        "course_id": req.course_id,
        "actor_id": req.actor_id,
        "question_title": req.question_title,
    }
    # 受理即返回：组件构造与推理全部在后台（E2 异步语义），异常由 execute 兜底回调 FAILED
    background.add_task(_execute_run, state, settings)
    return RunAccepted(run_id=req.run_id)


def _execute_run(state: RunState, settings: Settings) -> None:
    # 组件构造（Qdrant/LLM/MCP 连接）也可能抛异常，必须在进入 execute() 之前兜住：
    # 否则异常逃逸出后台任务，Java 侧永远收不到终态，任务会永久停在 RUNNING。
    try:
        compiled = _build_components(settings)
    except Exception:
        logger.exception("AI 组件初始化失败，回调 FAILED：run_id=%s", state["run_id"])
        report_failure(settings.java_base_url, settings.internal_token, state["run_id"])
        return
    asyncio.run(execute(compiled, state, settings.java_base_url, settings.internal_token))
