package com.campusoverflow.ai.domain;

import java.util.Collection;

/**
 * 证据块归属校验端口（只读）。Java 终审的最后防线：校验 Python 提交的证据块与引用块
 * 全部属于该任务绑定的课程，防止伪造/跨课程引用（B09 E5）。
 */
public interface CourseChunkLookup {

    /** 给定的块 ID 是否全部存在且属于该课程。 */
    boolean allBelongToCourse(Collection<Long> chunkIds, long courseId);

    /**
     * B10-1：给定的块 ID 是否全部存在、属于该课程，且来源版本未失效、状态可用。
     * 默认委托给旧方法，兼容已有测试桩；基础设施实现会追加 valid_to / material 状态过滤。
     */
    default boolean allUsableBelongToCourse(Collection<Long> chunkIds, long courseId) {
        return allBelongToCourse(chunkIds, courseId);
    }
}
