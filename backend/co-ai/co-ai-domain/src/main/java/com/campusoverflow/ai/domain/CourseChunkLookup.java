package com.campusoverflow.ai.domain;

import java.util.Collection;

/**
 * 证据块归属校验端口（只读）。Java 终审的最后防线：校验 Python 提交的证据块与引用块
 * 全部属于该任务绑定的课程，防止伪造/跨课程引用（B09 E5）。
 */
public interface CourseChunkLookup {

    /** 给定的块 ID 是否全部存在且属于该课程。 */
    boolean allBelongToCourse(Collection<Long> chunkIds, long courseId);
}
