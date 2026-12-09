package com.campusoverflow.discovery.domain.weekly;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import java.util.List;

/**
 * 课程周报快照：一周的问答活动汇总，按「课程 + 周」唯一，生成后不再变更。
 *
 * <p>为什么是快照而不是实时计算：周报进入教学记录后必须可追溯——统计口径、指标值应固化下来，
 * 否则以后修改判定规则会让历史周报漂移。因此首次生成即落表，后续读取直接取快照。
 */
public class WeeklyReport {

    private static final int RATE_SCALE = 4;

    private final Long id;
    private final long courseId;
    private final WeekWindow window;
    private final long newQuestions;
    private final long newAnswers;
    private final long acceptedAnswers;
    private final long unresolvedQuestions;
    private final long highGapCount;
    private final List<TagCount> topTags;
    private final Instant generatedAt;

    private WeeklyReport(Long id, long courseId, WeekWindow window, long newQuestions, long newAnswers,
                         long acceptedAnswers, long unresolvedQuestions, long highGapCount,
                         List<TagCount> topTags, Instant generatedAt) {
        this.id = id;
        this.courseId = courseId;
        this.window = window;
        this.newQuestions = nonNegative(newQuestions, "newQuestions");
        this.newAnswers = nonNegative(newAnswers, "newAnswers");
        this.acceptedAnswers = nonNegative(acceptedAnswers, "acceptedAnswers");
        this.unresolvedQuestions = nonNegative(unresolvedQuestions, "unresolvedQuestions");
        this.highGapCount = nonNegative(highGapCount, "highGapCount");
        this.topTags = List.copyOf(topTags);
        this.generatedAt = generatedAt;
    }

    public static WeeklyReport generate(long courseId, WeekWindow window, long newQuestions, long newAnswers,
                                        long acceptedAnswers, long unresolvedQuestions, long highGapCount,
                                        List<TagCount> topTags, Instant now) {
        if (window == null) {
            throw new BusinessRuleException("DIS-1006", "周报必须指定统计周");
        }
        return new WeeklyReport(null, courseId, window, newQuestions, newAnswers, acceptedAnswers,
                unresolvedQuestions, highGapCount, topTags, now);
    }

    public static WeeklyReport reconstitute(Long id, long courseId, WeekWindow window, long newQuestions,
                                            long newAnswers, long acceptedAnswers, long unresolvedQuestions,
                                            long highGapCount, List<TagCount> topTags, Instant generatedAt) {
        return new WeeklyReport(id, courseId, window, newQuestions, newAnswers, acceptedAnswers,
                unresolvedQuestions, highGapCount, topTags, generatedAt);
    }

    public WeeklyReport assignId(long newId) {
        return new WeeklyReport(newId, courseId, window, newQuestions, newAnswers, acceptedAnswers,
                unresolvedQuestions, highGapCount, topTags, generatedAt);
    }

    /** 采纳率 = 本期新增回答中已被采纳的比例；本期无回答时为 0。 */
    public double acceptanceRate() {
        if (newAnswers == 0) {
            return 0.0;
        }
        double raw = (double) acceptedAnswers / (double) newAnswers;
        double factor = Math.pow(10, RATE_SCALE);
        return Math.round(raw * factor) / factor;
    }

    public Long id() { return id; }
    public long courseId() { return courseId; }
    public WeekWindow window() { return window; }
    public long newQuestions() { return newQuestions; }
    public long newAnswers() { return newAnswers; }
    public long acceptedAnswers() { return acceptedAnswers; }
    public long unresolvedQuestions() { return unresolvedQuestions; }
    public long highGapCount() { return highGapCount; }
    public List<TagCount> topTags() { return topTags; }
    public Instant generatedAt() { return generatedAt; }

    private static long nonNegative(long value, String field) {
        if (value < 0) {
            throw new BusinessRuleException("DIS-1007", "周报统计值不能为负：" + field);
        }
        return value;
    }
}
