"""结构分块单测：章节识别、位置信息、页码、长段落滑窗。"""
from __future__ import annotations

from app.rag.chunker import chunk_markdown, estimate_tokens


def test_chunk_by_headings_and_chapter():
    md = "# 第一章 绪论\n\n数据结构是计算机的核心课程。\n\n## 1.1 线性表\n\n线性表包括数组和链表。"
    chunks = chunk_markdown(md)
    assert len(chunks) >= 2
    assert any(c.chapter == "第一章 绪论" for c in chunks)
    assert any(c.chapter == "1.1 线性表" for c in chunks)
    assert chunks[0].index == 0
    assert all(c.start_offset >= 0 and c.end_offset > c.start_offset for c in chunks)


def test_page_marker():
    md = "<!-- page: 7 -->\n\n第七页的内容。"
    chunks = chunk_markdown(md)
    assert chunks
    assert chunks[0].page_no == 7


def test_long_paragraph_splits_with_overlap():
    text = "线性表" * 500  # 超长中文段落
    chunks = chunk_markdown(text, max_tokens=80, overlap=10)
    assert len(chunks) > 1
    assert all(c.token_count <= 100 for c in chunks)


def test_token_estimate_cjk_and_ascii():
    assert estimate_tokens("数据结构") == 4
    assert estimate_tokens("abcd") == 1
    assert estimate_tokens("") == 0
