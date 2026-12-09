package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import java.time.Instant;

/**
 * 管理端举报筛选条件（B12-3）。各维度为 null 表示不限；时间按 created_at 的闭区间过滤。
 */
public record ReportAdminFilter(ReportStatus status, ReportTargetType targetType, ReportReasonType reasonType,
                                Long courseId, Instant from, Instant to) {

    public static ReportAdminFilter empty() {
        return new ReportAdminFilter(null, null, null, null, null, null);
    }
}
