package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.application.port.GapQueryPort;
import com.campusoverflow.discovery.domain.gap.FollowupStatus;
import com.campusoverflow.discovery.domain.gap.GapCandidate;
import com.campusoverflow.discovery.domain.gap.GapFollowup;
import com.campusoverflow.discovery.domain.gap.GapFollowupRepository;
import com.campusoverflow.discovery.domain.gap.GapLevel;
import com.campusoverflow.discovery.domain.gap.KnowledgeGapPolicy;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：课程困惑点报告与跟进标记。
 *
 * <p>判定规则全部委托给领域 {@link KnowledgeGapPolicy}，本类只负责取数、权限、参数校验与视图组装。
 * 数据来自 discovery 自己的搜索投影，不跨上下文查询 qa。
 */
@Service
@Transactional(readOnly = true)
public class KnowledgeGapService {

    static final int DEFAULT_WINDOW_DAYS = 30;
    static final int MAX_WINDOW_DAYS = 180;
    static final int DEFAULT_LIMIT = 20;
    static final int MAX_LIMIT = 50;
    private static final int TAG_CLUSTER_TOP = 5;

    private final GapQueryPort gaps;
    private final GapFollowupRepository followups;
    private final TeachingAccessGuard access;
    private final Clock clock;

    @Autowired
    public KnowledgeGapService(GapQueryPort gaps, GapFollowupRepository followups, TeachingAccessGuard access,
                               Clock clock) {
        this.gaps = gaps;
        this.followups = followups;
        this.access = access;
        this.clock = clock;
    }

    /** 兼容既有单元测试：默认 UTC 时钟。 */
    public KnowledgeGapService(GapQueryPort gaps, GapFollowupRepository followups, IdentityApi identity) {
        this(gaps, followups, new TeachingAccessGuard(identity), Clock.systemUTC());
    }

    /** 兼容既有单元测试：直接给定时钟。 */
    public KnowledgeGapService(GapQueryPort gaps, GapFollowupRepository followups, IdentityApi identity,
                               Clock clock) {
        this(gaps, followups, new TeachingAccessGuard(identity), clock);
    }

    public KnowledgeGapReport report(long courseId, Integer windowDays, String level, Integer limit, Actor actor) {
        authorize(courseId, actor);
        int window = windowDays(windowDays);
        GapLevel levelFilter = level(level);
        int size = limit(limit);
        Instant now = clock.instant();

        List<GapCandidate> candidates = gaps.loadCandidates(courseId, now.minus(window, ChronoUnit.DAYS));
        Map<String, Integer> openCountByTag = KnowledgeGapPolicy.countUnresolvedByTag(candidates);
        List<KnowledgeGapPolicy.Assessment> ranked = KnowledgeGapPolicy.rank(candidates, now, openCountByTag,
                candidates.size());
        Map<Long, GapFollowup> marks = followups.findByQuestionIds(
                ranked.stream().map(assessment -> assessment.candidate().questionId()).toList());

        List<KnowledgeGapView> items = ranked.stream()
                .filter(assessment -> levelFilter == null || assessment.level() == levelFilter)
                .limit(size)
                .map(assessment -> toView(assessment, marks.get(assessment.candidate().questionId())))
                .toList();
        return new KnowledgeGapReport(items, tagClusters(openCountByTag), window, now);
    }

    /** 覆盖写：同一问题重复标记即替换，天然幂等。 */
    @Transactional
    public GapFollowupView markFollowup(long courseId, long questionId, String status, String note, Actor actor) {
        authorize(courseId, actor);
        ensureQuestionInCourse(questionId, courseId);
        GapFollowup followup = GapFollowup.mark(questionId, courseId, FollowupStatus.of(status), note,
                actor.userId(), clock.instant());
        followups.save(followup);
        return new GapFollowupView(questionId, followup.status().name(), followup.note(), followup.handledAt());
    }

    /** 撤销跟进：删除记录即恢复「未跟进」，重复调用无副作用。 */
    @Transactional
    public void clearFollowup(long courseId, long questionId, Actor actor) {
        authorize(courseId, actor);
        ensureQuestionInCourse(questionId, courseId);
        followups.delete(questionId);
    }

    private void authorize(long courseId, Actor actor) {
        access.requireManager(courseId, actor);
    }

    private void ensureQuestionInCourse(long questionId, long courseId) {
        if (!gaps.existsInCourse(questionId, courseId)) {
            throw new NotFoundException("DIS-3002", "该问题不属于本课程");
        }
    }

    private static KnowledgeGapView toView(KnowledgeGapPolicy.Assessment assessment, GapFollowup mark) {
        GapCandidate candidate = assessment.candidate();
        return new KnowledgeGapView(candidate.questionId(), candidate.title(), candidate.answerCount(),
                candidate.score(), candidate.accepted(), candidate.tags(), candidate.lastActivityAt(),
                assessment.level().name(), assessment.gapScore(),
                assessment.reasons().stream().map(Enum::name).toList(),
                mark == null ? null : mark.status().name(),
                mark == null ? null : mark.note());
    }

    private static List<GapTagClusterView> tagClusters(Map<String, Integer> openCountByTag) {
        return openCountByTag.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(TAG_CLUSTER_TOP)
                .map(entry -> new GapTagClusterView(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static int windowDays(Integer raw) {
        return QueryBounds.windowDays(raw, DEFAULT_WINDOW_DAYS, MAX_WINDOW_DAYS, "统计窗口");
    }

    private static int limit(Integer raw) {
        return QueryBounds.limit(raw, DEFAULT_LIMIT, MAX_LIMIT);
    }

    private static GapLevel level(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return GapLevel.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("DIS-1003", "level 只能是 HIGH、MEDIUM 或 LOW");
        }
    }
}
