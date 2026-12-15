package com.campusoverflow.ai.application;

/**
 * AI 生成计费额度视图：某个问题对当前用户的免费剩余次数与下一次生成所需积分。
 *
 * @param questionId    问题 ID
 * @param usedAttempts  当前用户在该问题上的累计生成次数（跨版本）
 * @param freeRemaining 剩余免费次数
 * @param nextCost      下一次生成需扣的积分（0 表示仍免费）
 * @param pointsBalance 当前用户可用积分余额
 */
public record AiQuotaView(
        long questionId,
        long usedAttempts,
        int freeRemaining,
        int nextCost,
        int pointsBalance) {
}
