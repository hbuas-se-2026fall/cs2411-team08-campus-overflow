package com.campusoverflow.ai.application;

/** 证据块读模型（供 MCP load_chunk 工具返回：文本 + 引用定位）。 */
public record ChunkView(
        long id,
        long materialId,
        long courseId,
        String content,
        String chapter,
        Integer pageNo,
        Integer startOffset,
        Integer endOffset) {
}
