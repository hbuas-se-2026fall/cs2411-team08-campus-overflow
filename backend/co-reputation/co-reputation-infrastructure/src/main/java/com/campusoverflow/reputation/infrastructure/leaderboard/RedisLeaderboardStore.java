package com.campusoverflow.reputation.infrastructure.leaderboard;

import com.campusoverflow.reputation.application.LeaderboardPeriod;
import com.campusoverflow.reputation.application.LeaderboardStore;
import com.campusoverflow.reputation.domain.AcademicTerm;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Component;

/**
 * 排行榜：每个周期一个 ZSET（lb:week:{ISO周} / lb:month:{自然月} / lb:term:{学期}），ZINCRBY 维护。
 * B07：replace 支持由账本流水重放整体重建一个周期榜单（DEL 后全量写入并恢复 TTL）。
 */
@Component
public class RedisLeaderboardStore implements LeaderboardStore {

    private final StringRedisTemplate redis;

    public RedisLeaderboardStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void increment(long userId, int delta, Instant at) {
        String member = String.valueOf(userId);
        incr(keyOf(LeaderboardPeriod.WEEK, AcademicTerm.weekKey(at)), member, delta, ttl(LeaderboardPeriod.WEEK));
        incr(keyOf(LeaderboardPeriod.MONTH, AcademicTerm.monthKey(at)), member, delta, ttl(LeaderboardPeriod.MONTH));
        incr(keyOf(LeaderboardPeriod.TERM, AcademicTerm.termKey(at)), member, delta, ttl(LeaderboardPeriod.TERM));
    }

    private void incr(String key, String member, int delta, Duration ttl) {
        redis.opsForZSet().incrementScore(key, member, delta);
        redis.expire(key, ttl);
    }

    @Override
    public List<Entry> top(LeaderboardPeriod period, Instant at, int limit) {
        String key = switch (period) {
            case WEEK -> keyOf(period, AcademicTerm.weekKey(at));
            case MONTH -> keyOf(period, AcademicTerm.monthKey(at));
            case TERM -> keyOf(period, AcademicTerm.termKey(at));
            case ALL -> throw new IllegalArgumentException("总榜不由 Redis 提供");
        };
        Set<TypedTuple<String>> tuples = redis.opsForZSet().reverseRangeWithScores(key, 0, limit - 1L);
        if (tuples == null) {
            return List.of();
        }
        return tuples.stream()
                .filter(t -> t.getValue() != null && t.getScore() != null)
                .map(t -> new Entry(Long.parseLong(t.getValue()), Math.round(t.getScore())))
                .toList();
    }

    @Override
    public void replace(LeaderboardPeriod period, String keySuffix, Map<Long, Long> scores) {
        String key = keyOf(period, keySuffix);
        redis.delete(key);
        if (!scores.isEmpty()) {
            Set<TypedTuple<String>> tuples = scores.entrySet().stream()
                    .map(e -> TypedTuple.of(String.valueOf(e.getKey()), (double) e.getValue()))
                    .collect(java.util.stream.Collectors.toSet());
            redis.opsForZSet().add(key, tuples);
        }
        redis.expire(key, ttl(period));
    }

    private static String keyOf(LeaderboardPeriod period, String suffix) {
        return "lb:" + period.name().toLowerCase() + ":" + suffix;
    }

    private static Duration ttl(LeaderboardPeriod period) {
        return switch (period) {
            case WEEK -> Duration.ofDays(15);
            case MONTH -> Duration.ofDays(40);
            case TERM -> Duration.ofDays(200);
            case ALL -> throw new IllegalArgumentException("总榜不由 Redis 提供");
        };
    }
}
