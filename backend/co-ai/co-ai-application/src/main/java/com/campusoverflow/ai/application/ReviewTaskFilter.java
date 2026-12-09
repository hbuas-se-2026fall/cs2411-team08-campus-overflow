package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskStatus;

/** 教师队列过滤条件；waitingHours 表示「创建时间早于 N 小时前」。 */
public record ReviewTaskFilter(
        ReviewTaskStatus status,
        ReviewTaskReason reason,
        Integer minPriority,
        Integer waitingHours) {
}
