"""Markdown 结构感知分块（采纳 HelloAgents 第八章）。

按标题层级识别章节，段落聚合，超过 token 上限再滑窗切分并保留 overlap；
每块带 start/end/chapter/page，供引用定位。纯逻辑，无外部依赖，便于单测。
"""
from __future__ import annotations

import re
from dataclasses import dataclass


@dataclass(frozen=True)
class Chunk:
    index: int
    content: str
    chapter: str
    page_no: int | None
    start_offset: int
    end_offset: int
    token_count: int


_HEADING = re.compile(r"^(#{1,6})\s+(.*)$")
_PAGE_MARK = re.compile(r"<!--\s*page:\s*(\d+)\s*-->", re.IGNORECASE)


def estimate_tokens(text: str) -> int:
    """粗估 token 数：中文按 1 字/token，英文按 4 字符/token。仅用于控制块大小。"""
    cjk = len(re.findall(r"[\u4e00-\u9fff]", text))
    rest = len(text) - cjk
    return cjk + (rest + 3) // 4


def _split_long_paragraph(text: str, max_tokens: int, overlap: int) -> list[str]:
    """对超长段落按字符滑窗切分（以估算 token 控制），保留 overlap。"""
    if estimate_tokens(text) <= max_tokens:
        return [text]
    step = max(1, int(max_tokens * 0.75))  # 中文为主时 token≈字符
    pieces: list[str] = []
    start = 0
    while start < len(text):
        end = min(len(text), start + step)
        pieces.append(text[start:end].strip())
        if end >= len(text):
            break
        start = max(start + 1, end - overlap)
    return [p for p in pieces if p]


def chunk_markdown(
    markdown: str,
    max_tokens: int = 400,
    overlap: int = 40,
) -> list[Chunk]:
    """把 Markdown 切成带位置信息的块。

    - 以 ATX 标题划分章节，# 层级越深章节越具体；标题本身并入其后的块。
    - 空行分段；段落过长则滑窗切分。
    - `<!-- page: N -->` 标记更新当前页码，写入后续块。
    """
    lines = markdown.splitlines(keepends=True)
    blocks: list[tuple[str, str, int | None, int]] = []  # (text, chapter, page, offset)
    chapter = ""
    page: int | None = None
    offset = 0
    buf: list[str] = []
    buf_start = 0

    def flush() -> None:
        nonlocal buf, buf_start
        text = "".join(buf).strip()
        if text:
            blocks.append((text, chapter, page, buf_start))
        buf = []

    for line in lines:
        page_match = _PAGE_MARK.search(line)
        if page_match:
            flush()
            page = int(page_match.group(1))
            offset += len(line)
            buf_start = offset
            continue
        heading = _HEADING.match(line.rstrip("\n"))
        if heading:
            flush()
            chapter = heading.group(2).strip()
            buf = [line]
            buf_start = offset
        elif line.strip() == "":
            flush()
        else:
            if not buf:
                buf_start = offset
            buf.append(line)
        offset += len(line)

    flush()

    chunks: list[Chunk] = []
    for text, ch, pg, start in blocks:
        for piece in _split_long_paragraph(text, max_tokens, overlap):
            pos = text.find(piece)
            abs_start = start + (pos if pos >= 0 else 0)
            chunks.append(Chunk(
                index=len(chunks),
                content=piece,
                chapter=ch,
                page_no=pg,
                start_offset=abs_start,
                end_offset=abs_start + len(piece),
                token_count=estimate_tokens(piece),
            ))
    return chunks
