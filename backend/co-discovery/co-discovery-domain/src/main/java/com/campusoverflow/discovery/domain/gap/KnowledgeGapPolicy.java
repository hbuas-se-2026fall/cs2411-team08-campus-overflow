package com.campusoverflow.discovery.domain.gap;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 困惑点规则引擎（纯 Java，无框架依赖）。
 *
 * <p>把「学生卡在哪里」转成可解释的分数：每条规则贡献固定分值并留下 {@link GapReason}，
 * 前端据此说明判定依据，而不是只给一个黑箱排序结果。阈值集中在本类，便于教学口径调整。
 */
public final class KnowledgeGapPolicy {

    public static final int NO_ANSWER_POINTS = 40;
    public static final int NO_ANSWER_STALE_POINTS = 15;
    public static final int UNSOLVED_POINTS = 20;
    public static final int UNSOLVED_STALE_POINTS = 10;
    public static final int NEGATIVE_SCORE_MAX_POINTS = 20;
    public static final int TAG_CLUSTER_POINTS = 10;

    public static final int NO_ANSWER_STALE_DAYS = 7;
    public static final int UNSOLVED_STALE_DAYS = 14;
    public static final int TAG_CLUSTER_MIN_OPEN = 5;

    public static final int HIGH_THRESHOLD = 60;
    public static final int MEDIUM_THRESHOLD = 30;

    private KnowledgeGapPolicy() {
    }

    /** 单条困惑点的评估结果。 */
    public record Assessment(GapCandidate candidate, int gapScore, GapLevel level, List<GapReason> reasons) {

        public Assessment {
            reasons = List.copyOf(reasons);
        }
    }

    /**
     * 评估一条候选。
     *
     * @param clusterOpenCount 该候选所含标签中「未解决数最多」的那个标签的未解决条数，用于共性难点加权
     */
    public static Assessment assess(GapCandidate candidate, Instant now, int clusterOpenCount) {
        if (candidate.accepted()) {
            // 已采纳即有结论，不再算困惑点（负分也由采纳动作覆盖）
            return new Assessment(candidate, 0, GapLevel.LOW, List.of());
        }
        int score = 0;
        List<GapReason> reasons = new ArrayList<>();
        if (candidate.answerCount() == 0) {
            score += NO_ANSWER_POINTS;
            reasons.add(GapReason.NO_ANSWER);
            if (isStale(candidate.lastActivityAt(), now, NO_ANSWER_STALE_DAYS)) {
                score += NO_ANSWER_STALE_POINTS;
                reasons.add(GapReason.NO_ANSWER_STALE);
            }
        } else {
            score += UNSOLVED_POINTS;
            reasons.add(GapReason.UNSOLVED);
            if (isStale(candidate.lastActivityAt(), now, UNSOLVED_STALE_DAYS)) {
                score += UNSOLVED_STALE_POINTS;
                reasons.add(GapReason.UNSOLVED_STALE);
            }
        }
        if (candidate.score() < 0) {
            score += Math.min(NEGATIVE_SCORE_MAX_POINTS, -candidate.score() * 2);
            reasons.add(GapReason.NEGATIVE_SCORE);
        }
        if (clusterOpenCount >= TAG_CLUSTER_MIN_OPEN) {
            score += TAG_CLUSTER_POINTS;
            reasons.add(GapReason.TAG_CLUSTER);
        }
        return new Assessment(candidate, score, levelOf(score), reasons);
    }

    /** 按分值降序、越久无动静越靠前、问题 ID 兜底保证顺序稳定，并截断到 limit。 */
    public static List<Assessment> rank(List<GapCandidate> candidates, Instant now,
                                        Map<String, Integer> openCountByTag, int limit) {
        return candidates.stream()
                .filter(candidate -> !candidate.accepted())
                .map(candidate -> assess(candidate, now, maxOpenCount(candidate, openCountByTag)))
                .filter(assessment -> assessment.gapScore() > 0)
                .sorted(Comparator
                        .comparingInt(Assessment::gapScore).reversed()
                        .thenComparing(assessment -> assessment.candidate().lastActivityAt())
                        .thenComparingLong(assessment -> assessment.candidate().questionId()))
                .limit(Math.max(limit, 0))
                .toList();
    }

    /** 标签 → 未解决条数，用于共性难点统计（周报复用同一口径）。 */
    public static Map<String, Integer> countUnresolvedByTag(List<GapCandidate> candidates) {
        Map<String, Integer> counts = new HashMap<>();
        candidates.stream()
                .filter(GapCandidate::unresolved)
                .forEach(candidate -> candidate.tags()
                        .forEach(tag -> counts.merge(tag, 1, Integer::sum)));
        return counts;
    }

    private static int maxOpenCount(GapCandidate candidate, Map<String, Integer> openCountByTag) {
        return candidate.tags().stream()
                .mapToInt(tag -> openCountByTag.getOrDefault(tag, 0))
                .max()
                .orElse(0);
    }

    private static boolean isStale(Instant lastActivityAt, Instant now, int days) {
        return lastActivityAt.isBefore(now.minus(days, ChronoUnit.DAYS));
    }

    private static GapLevel levelOf(int score) {
        if (score >= HIGH_THRESHOLD) {
            return GapLevel.HIGH;
        }
        if (score >= MEDIUM_THRESHOLD) {
            return GapLevel.MEDIUM;
        }
        return GapLevel.LOW;
    }
}
