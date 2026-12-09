package com.campusoverflow.discovery.application;

import java.time.Instant;
import java.util.List;

/**
 * 课程周报视图。
 *
 * @param week                ISO 周次标签，如 2026-W49
 * @param weekStart           周一（含）
 * @param weekEnd             周日（含）
 * @param acceptanceRate      本期新增回答中已被采纳的比例（0–1，四位小数）
 * @param unresolvedQuestions 课程当前未解决存量（无采纳答案），看「积压」而非「本周新增」
 * @param highGapCount        该周活跃问题中 HIGH 级困惑点数量
 */
public record WeeklyReportView(long courseId, String week, String weekStart, String weekEnd,
                               long newQuestions, long newAnswers, long acceptedAnswers,
                               double acceptanceRate, long unresolvedQuestions, long highGapCount,
                               List<TagView> topTags, Instant generatedAt) {

    public record TagView(String tag, long questionCount) {
    }
}
