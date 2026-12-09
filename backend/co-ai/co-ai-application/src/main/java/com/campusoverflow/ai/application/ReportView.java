package com.campusoverflow.ai.application;

import java.time.Instant;

/** 举报视图（B10-3）。merged=true 表示本次提交并入既有举报，未新建。 */
public record ReportView(
        long id,
        long courseId,
        long questionId,
        String targetType,
        long targetId,
        long reporterId,
        String reasonType,
        String detail,
        String status,
        int mergedCount,
        Long reviewTaskId,
        boolean merged,
        Instant createdAt) {
}
