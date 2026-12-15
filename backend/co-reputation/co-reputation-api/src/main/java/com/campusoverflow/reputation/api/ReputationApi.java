package com.campusoverflow.reputation.api;

import java.util.Collection;
import java.util.Map;

/** Reputation 上下文对外查询接口。 */
public interface ReputationApi {
    ReputationSummary summary(long userId);

    Map<Long, Integer> reputations(Collection<Long> userIds);

    /**
     * 消费个人可用积分（如 AI 生成计费）：幂等由 commandId 保证，余额不足抛 REP-1002。
     * 返回本次是否真实扣款（重复 commandId 返回 false）。
     */
    boolean consumePoints(long userId, int points, String commandId, String refType, long refId);

    /** 查询个人可用积分余额（AI 生成计费展示用）。 */
    int availablePoints(long userId);
}
