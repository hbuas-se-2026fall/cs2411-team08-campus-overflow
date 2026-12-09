"""pydantic 公共基类：接受 Java 侧 camelCase JSON 字段（B09 联调修复）。

Java（Jackson）与项目 JSON 契约统一为 camelCase（runId/courseId/...），
Python 内部命名保持 snake_case；populate_by_name 保证两种风格都能解析。
"""
from __future__ import annotations

from pydantic import BaseModel, ConfigDict
from pydantic.alias_generators import to_camel


class CamelModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)
