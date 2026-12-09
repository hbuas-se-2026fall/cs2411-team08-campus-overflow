package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.Report;
import java.time.Instant;

/** 管理端举报行（B12-3）：比学生/教师视图多出处理时间与审核任务关联，便于跨课程巡检。 */
public record AdminReportView(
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
        Instant createdAt,
        Instant resolvedAt) {

    public static AdminReportView of(Report r) {
        return new AdminReportView(r.id(), r.courseId(), r.questionId(), r.targetType().name(), r.targetId(),
                r.reporterId(), r.reasonType().name(), r.detail(), r.status().name(), r.mergedCount(),
                r.reviewTaskId(), r.createdAt(), r.resolvedAt());
    }
}
