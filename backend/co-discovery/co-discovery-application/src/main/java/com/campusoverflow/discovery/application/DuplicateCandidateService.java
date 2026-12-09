package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.application.port.DuplicateQueryPort;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidate;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidatePolicy;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidateRepository;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.discovery.domain.duplicate.QuestionProfile;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：重复问题候选的扫描、列表与忽略。
 *
 * <p>本轮只做「发现 + 忽略」：真正的合并要转移回答、投票与采纳关系，属 qa 聚合的职责，单独立批。
 * 扫描是显式 POST 而不是 GET 副作用，便于前端按钮触发与审计。
 */
@Service
@Transactional
public class DuplicateCandidateService {

    static final int DEFAULT_WINDOW_DAYS = 180;
    static final int MAX_WINDOW_DAYS = 720;
    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 200;

    private static final String MISSING_TITLE = "(问题已删除或不可见)";

    private final DuplicateCandidateRepository candidates;
    private final DuplicateQueryPort queries;
    private final TeachingAccessGuard access;
    private final Clock clock;

    @Autowired
    public DuplicateCandidateService(DuplicateCandidateRepository candidates, DuplicateQueryPort queries,
                                     TeachingAccessGuard access, Clock clock) {
        this.candidates = candidates;
        this.queries = queries;
        this.access = access;
        this.clock = clock;
    }

    /** 扫描课程内近 windowDays 天活跃的问题，落表并返回本次结果。 */
    public DuplicateScanView scan(long courseId, Integer windowDays, Integer limit, Actor actor) {
        access.requireManager(courseId, actor);
        int window = QueryBounds.windowDays(windowDays, DEFAULT_WINDOW_DAYS, MAX_WINDOW_DAYS, "扫描窗口");
        int size = QueryBounds.limit(limit, DEFAULT_LIMIT, MAX_LIMIT);
        Instant now = clock.instant();

        List<QuestionProfile> profiles = queries.loadProfiles(courseId, now.minus(window, ChronoUnit.DAYS));
        Map<Long, String> titles = new HashMap<>();
        profiles.forEach(profile -> titles.put(profile.questionId(), profile.title()));
        List<DuplicateCandidatePolicy.Match> matches = DuplicateCandidatePolicy.detect(profiles,
                DuplicateCandidatePolicy.DEFAULT_MIN_SIMILARITY, size);

        int created = 0;
        int updated = 0;
        List<DuplicateCandidateView> items = new ArrayList<>(matches.size());
        for (DuplicateCandidatePolicy.Match match : matches) {
            DuplicateCandidate existing = candidates
                    .find(courseId, match.sourceQuestionId(), match.targetQuestionId())
                    .orElse(null);
            DuplicateCandidate saved = existing == null
                    ? candidates.save(DuplicateCandidate.detect(courseId, match.sourceQuestionId(),
                            match.targetQuestionId(), match.similarity(), match.sharedTags(), now))
                    : candidates.save(existing.refresh(match.similarity(), match.sharedTags()));
            if (existing == null) {
                created++;
            } else {
                updated++;
            }
            items.add(toView(saved, titles));
        }
        return new DuplicateScanView(matches.size(), created, updated, items);
    }

    /** 候选列表，默认只看待处理。 */
    public List<DuplicateCandidateView> list(long courseId, String status, Integer limit, Actor actor) {
        access.requireManager(courseId, actor);
        DuplicateStatus filter = status == null || status.isBlank()
                ? DuplicateStatus.PENDING
                : DuplicateStatus.of(status);
        return queries.loadCandidates(courseId, filter, QueryBounds.limit(limit, DEFAULT_LIMIT, MAX_LIMIT));
    }

    /** 忽略候选（幂等：重复忽略保持首次处置人与时间）。 */
    public void dismiss(long courseId, long candidateId, Actor actor) {
        access.requireManager(courseId, actor);
        DuplicateCandidate candidate = candidates.findById(candidateId)
                .filter(item -> item.belongsTo(courseId))
                .orElseThrow(() -> new NotFoundException("DIS-3003", "重复候选不存在"));
        candidates.save(candidate.dismiss(actor.userId(), clock.instant()));
    }

    private static DuplicateCandidateView toView(DuplicateCandidate candidate, Map<Long, String> titles) {
        return new DuplicateCandidateView(candidate.id(), candidate.courseId(),
                candidate.sourceQuestionId(), titles.getOrDefault(candidate.sourceQuestionId(), MISSING_TITLE),
                candidate.targetQuestionId(), titles.getOrDefault(candidate.targetQuestionId(), MISSING_TITLE),
                candidate.similarity(), candidate.sharedTags(), candidate.status().name(),
                candidate.detectedAt(), candidate.handledAt());
    }
}
