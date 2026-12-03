"""AI 服务 FastAPI 入口。

分层反转：Java 是业务主脑（任务/权限/事务/终审），本服务是 langgraph 推理子脑，
Java 经 REST 发起一次任务；agent 经 MCP 只读工具补证据，结束经唯一写入口提交草稿。
"""
from __future__ import annotations

from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.api import health, materials, runs


@asynccontextmanager
async def lifespan(app: FastAPI):
    # P0：仅启动健康检查；Qdrant/MCP 连接将在 P1/P2 接入时在此初始化。
    yield


app = FastAPI(title="CampusOverflow AI Service", version="0.1.0", lifespan=lifespan)
app.include_router(health.router)
app.include_router(runs.router)
app.include_router(materials.router)
