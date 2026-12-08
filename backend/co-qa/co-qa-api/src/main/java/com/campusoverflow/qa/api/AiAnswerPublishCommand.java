package com.campusoverflow.qa.api;

import java.time.Instant;

/**
 * AI 辅助回答的发布命令（发布语言）。
 * 由 co-ai 的审核用例在教师通过后发出；reviewerId 即正式回答的作者（B10 方案 D2）。
 */
public record AiAnswerPublishCommand(
        long questionId,
        long reviewerId,
        String content,
        long aiDraftId,
        Instant occurredAt) {
}
