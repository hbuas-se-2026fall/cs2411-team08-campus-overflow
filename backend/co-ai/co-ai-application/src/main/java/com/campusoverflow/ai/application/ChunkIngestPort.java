package com.campusoverflow.ai.application;

import java.util.List;

/** 分块登记端口：ai_chunk 是引用校验与 load_chunk 的真相源，Java 侧持久化（B09 打通 B08 缺口）。 */
public interface ChunkIngestPort {

    /** 删除资料旧块并写入新块（原子的版本切换），返回与 chunks 顺序一致的自增块 ID。 */
    List<Long> replaceChunks(long materialId, long courseId, List<ChunkMeta> chunks);

    /** B10-1：登记块时带上资料版本与来源哈希；默认委托旧方法，兼容已有测试桩。 */
    default List<Long> replaceChunks(long materialId, long courseId, int versionNo,
                                     String sourceHash, List<ChunkMeta> chunks) {
        return replaceChunks(materialId, courseId, chunks);
    }
}
