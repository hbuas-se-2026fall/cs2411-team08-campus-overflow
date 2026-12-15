"""资料解析：MarkItDown 统一转 Markdown（采纳 HelloAgents 第八章）。

不信任文件名/扩展名，按白名单限制类型；二进制从受控存储路径读取，不走 MCP。
"""
from __future__ import annotations

from pathlib import Path

ALLOWED_SUFFIXES = {".pdf", ".md", ".markdown", ".txt", ".doc", ".docx"}
MAX_BYTES = 20 * 1024 * 1024  # 20MB


class ParseError(Exception):
    pass


def validate_storage(storage_path: str, base_dir: str) -> Path:
    """校验路径在受控目录内、扩展名白名单、大小上限，防止路径穿越。"""
    base = Path(base_dir).resolve()
    target = (base / Path(storage_path).name).resolve()
    if base not in target.parents:
        raise ParseError("存储路径越界")
    suffix = target.suffix.lower()
    if suffix not in ALLOWED_SUFFIXES:
        raise ParseError(f"不支持的资料类型：{suffix}")
    if not target.is_file():
        raise ParseError("资料文件不存在")
    if target.stat().st_size > MAX_BYTES:
        raise ParseError("资料超过大小上限")
    return target


def to_markdown(path: Path) -> str:
    """用 MarkItDown 把 PDF/Markdown/docx 统一转为 Markdown 文本。"""
    try:
        from markitdown import MarkItDown
    except ImportError as exc:
        raise ParseError("markitdown 未安装") from exc
    md = MarkItDown()
    result = md.convert(str(path))
    text = result.text_content if hasattr(result, "text_content") else str(result)
    if not text or not text.strip():
        raise ParseError("解析结果为空")
    return text
