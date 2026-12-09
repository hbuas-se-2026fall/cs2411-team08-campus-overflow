package com.campusoverflow.ai.application;

/** 举报提交命令（B10-3）。接口层 JSON → 应用层的窄对象。 */
public record SubmitReportCommand(
        String targetType,
        long targetId,
        long questionId,
        String reasonType,
        String detail) {
}
