package com.campusoverflow.ai.application;

import java.util.Optional;

/** 证据块只读端口（MCP load_chunk 工具数据源）。ai_chunk 由 B08 建表、Python 写入。 */
public interface CourseChunkReader {

    Optional<ChunkView> findById(long chunkId);
}
