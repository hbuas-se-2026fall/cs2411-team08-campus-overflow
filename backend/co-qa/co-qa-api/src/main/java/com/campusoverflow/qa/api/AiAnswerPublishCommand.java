package com.campusoverflow.qa.api;

import java.time.Instant;

/**
 * AI 回答的发布命令（发布语言）。
 * 由 co-ai 的审核用例在教师通过后发出；reviewerId 即正式回答的作者（B10 方案 D2）。
 *
 * <p>{@code origin} 决定回答的来源标记：草稿原文未改 → AI（「AI 参考」区），
 * 教师修订过 → AI_ASSISTED（普通回答列表）。判定在 co-ai 侧完成，qa 只负责映射落库。
 */
public record AiAnswerPublishCommand(
        long questionId,
        long reviewerId,
        String content,
        long aiDraftId,
        AiAnswerOrigin origin,
        Instant occurredAt) {

    public AiAnswerPublishCommand {
        if (origin == null) {
            throw new IllegalArgumentException("origin 不能为空");
        }
    }
}
