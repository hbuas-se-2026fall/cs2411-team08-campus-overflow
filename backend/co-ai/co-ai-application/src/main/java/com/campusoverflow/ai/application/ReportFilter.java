package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.ReportStatus;

/** 举报列表过滤（B10-3）。 */
public record ReportFilter(ReportStatus status) {
}
