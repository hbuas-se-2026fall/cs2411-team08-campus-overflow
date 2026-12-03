package com.campusoverflow.ai.application;

/** 入库分块元数据（Python 解析分块后回调登记，Java 落 ai_chunk 并返回自增块 ID）。 */
public record ChunkMeta(
        int index,
        String content,
        String chapter,
        Integer pageNo,
        Integer startOffset,
        Integer endOffset,
        int tokenCount) {
}
