package com.campusoverflow.ai.domain;

import java.time.Instant;

/** 教师审核队列过滤条件。createdBefore 用于「等待时间」筛选（早于该时刻创建的任务）。 */
public record ReviewTaskQuery(
        long courseId,
        ReviewTaskStatus status,
        ReviewTaskReason reason,
        Integer minPriority,
        Instant createdBefore) {
}
