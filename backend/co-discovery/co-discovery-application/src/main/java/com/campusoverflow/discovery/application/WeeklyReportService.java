package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.application.port.GapQueryPort;
import com.campusoverflow.discovery.domain.gap.GapCandidate;
import com.campusoverflow.discovery.domain.gap.GapLevel;
import com.campusoverflow.discovery.domain.gap.KnowledgeGapPolicy;
import com.campusoverflow.discovery.domain.weekly.TagCount;
import com.campusoverflow.discovery.domain.weekly.WeekWindow;
import com.campusoverflow.discovery.domain.weekly.WeeklyReport;
import com.campusoverflow.discovery.domain.weekly.WeeklyReportRepository;
import com.campusoverflow.qa.api.QaActivityApi;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：课程教学周报。
 *
 * <p>指标口径拆两处负责：问答活动（新增问题/回答/采纳）来自 qa 上下文的发布语言，
 * 教学难点（HIGH 级困惑点）来自 discovery 自己的投影判定。周报首次请求即固化落表，
 * 之后同课程同周直接读快照，保证历史周报不随后续规则调整而漂移。
 */
@Service
@Transactional
public class WeeklyReportService {

    private final WeeklyReportRepository reports;
    private final QaActivityApi activity;
    private final GapQueryPort gaps;
    private final TeachingAccessGuard access;
    private final Clock clock;

    @Autowired
    public WeeklyReportService(WeeklyReportRepository reports, QaActivityApi activity, GapQueryPort gaps,
                               TeachingAccessGuard access, Clock clock) {
        this.reports = reports;
        this.activity = activity;
        this.gaps = gaps;
        this.access = access;
        this.clock = clock;
    }

    /** 最近一个已结束的完整周。 */
    public WeeklyReportView latest(long courseId, Actor actor) {
        access.requireManager(courseId, actor);
        return toView(loadOrGenerate(courseId, WeekWindow.latestComplete(clock.instant())));
    }

    /** 指定 ISO 周，如 {@code 2026-W49}。 */
    public WeeklyReportView byWeek(long courseId, String week, Actor actor) {
        access.requireManager(courseId, actor);
        WeekWindow window = WeekWindow.parse(week);
        if (window.start().isAfter(WeekWindow.latestComplete(clock.instant()).start())) {
            throw new BusinessRuleException("DIS-1008", "该周尚未结束，无法生成周报");
        }
        return toView(loadOrGenerate(courseId, window));
    }

    private WeeklyReport loadOrGenerate(long courseId, WeekWindow window) {
        return reports.find(courseId, window.start())
                .orElseGet(() -> reports.saveIfAbsent(generate(courseId, window)));
    }

    private WeeklyReport generate(long courseId, WeekWindow window) {
        QaActivityApi.CourseActivity snapshot = activity.activity(courseId, window.from(), window.to());
        List<TagCount> topTags = snapshot.topTags().stream()
                .map(tag -> new TagCount(tag.tag(), tag.questionCount()))
                .toList();
        return WeeklyReport.generate(courseId, window, snapshot.newQuestions(), snapshot.newAnswers(),
                snapshot.acceptedAnswers(), snapshot.unresolvedQuestions(),
                highGapCount(courseId, window), topTags, clock.instant());
    }

    /** 该周内有活动的问题里，以「周末」为基准判定为 HIGH 的困惑点数量。 */
    private long highGapCount(long courseId, WeekWindow window) {
        List<GapCandidate> candidates = gaps.loadCandidates(courseId, window.from()).stream()
                .filter(candidate -> candidate.lastActivityAt() != null
                        && candidate.lastActivityAt().isBefore(window.to()))
                .toList();
        if (candidates.isEmpty()) {
            return 0L;
        }
        Map<String, Integer> openByTag = KnowledgeGapPolicy.countUnresolvedByTag(candidates);
        return KnowledgeGapPolicy.rank(candidates, window.to(), openByTag, candidates.size()).stream()
                .filter(assessment -> assessment.level() == GapLevel.HIGH)
                .count();
    }

    private static WeeklyReportView toView(WeeklyReport report) {
        return new WeeklyReportView(report.courseId(), report.window().label(),
                report.window().start().toString(), report.window().endInclusive().toString(),
                report.newQuestions(), report.newAnswers(), report.acceptedAnswers(),
                report.acceptanceRate(), report.unresolvedQuestions(), report.highGapCount(),
                report.topTags().stream()
                        .map(tag -> new WeeklyReportView.TagView(tag.tag(), tag.questionCount()))
                        .toList(),
                report.generatedAt());
    }
}
