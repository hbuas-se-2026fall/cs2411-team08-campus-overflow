package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.application.port.DuplicateQueryPort;
import com.campusoverflow.discovery.application.port.DuplicateQueryPort.ProjectedQuestion;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidate;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidatePolicy;
import com.campusoverflow.discovery.domain.duplicate.DuplicateCandidateRepository;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.discovery.domain.duplicate.QuestionProfile;
import com.campusoverflow.qa.api.MergeQuestionsApi;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeQuestionsCommand;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeResult;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.Guard;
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
 * 用例：重复问题候选的扫描、列表、忽略与合并。
 *
 * <p>合并只做编排：能不能合、怎么迁移由 qa 侧的 {@link MergeQuestionsApi} 决定。
 * discovery 负责三件它独有的事——教学权限、候选状态、悬赏投影判断。
 *
 * <p>整个方法在一个事务内：候选置 MERGED 与 qa 的迁移同生共死，任一步失败都回滚到 PENDING，
 * 可以安全重试。
 */
@Service
@Transactional
public class DuplicateCandidateService {

    static final int DEFAULT_WINDOW_DAYS = 180;
    static final int MAX_WINDOW_DAYS = 720;
    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 200;
    static final int REASON_MIN = 2;
    static final int REASON_MAX = 200;

    private static final String MISSING_TITLE = "(问题已删除或不可见)";

    private final DuplicateCandidateRepository candidates;
    private final DuplicateQueryPort queries;
    private final MergeQuestionsApi merges;
    private final TeachingAccessGuard access;
    private final Clock clock;

    @Autowired
    public DuplicateCandidateService(DuplicateCandidateRepository candidates, DuplicateQueryPort queries,
                                     MergeQuestionsApi merges, TeachingAccessGuard access, Clock clock) {
        this.candidates = candidates;
        this.queries = queries;
        this.merges = merges;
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
        DuplicateCandidate candidate = load(courseId, candidateId);
        candidates.save(candidate.dismiss(actor.userId(), clock.instant()));
    }

    /**
     * 按候选把源问题合并进目标问题。
     *
     * @param targetQuestionId   保留的目标问题（路径参数）
     * @param sourceQuestionId   被合并的源问题
     * @param reason             合并原因，落审计与合并留痕
     */
    public DuplicateMergeView merge(long targetQuestionId, long sourceQuestionId, String reason, Actor actor) {
        String why = Guard.requireText(reason, REASON_MIN, REASON_MAX, "DIS-1015", "合并原因");
        if (sourceQuestionId == targetQuestionId) {
            // 与 qa 共用错误码，避免同一条规则在两处给出不同解释
            throw new BusinessRuleException("QA-1033", "不能把问题合并到自身");
        }

        ProjectedQuestion source = queries.findProjected(sourceQuestionId)
                .orElseThrow(() -> new NotFoundException("DIS-3004", "源问题不存在或不可见"));
        if (source.courseId() == null) {
            throw new BusinessRuleException("QA-1034", "只能合并同一课程下的问题");
        }
        long courseId = source.courseId();
        access.requireManager(courseId, actor);

        DuplicateCandidate candidate = loadPair(courseId, sourceQuestionId, targetQuestionId);
        if (candidate.status() == DuplicateStatus.DISMISSED) {
            throw new ConflictException("DIS-1012", "该候选已被忽略，不能合并");
        }
        if (source.bountyOpen()) {
            throw new BusinessRuleException("DIS-1014", "源问题有进行中的悬赏，请先结算或关闭后再合并");
        }

        MergeResult result = merges.merge(new MergeQuestionsCommand(sourceQuestionId, targetQuestionId,
                actor.userId(), why, source.bountyOpen(), candidate.id()));
        markHandled(candidate, actor.userId());
        return new DuplicateMergeView(candidate.id(), result.sourceQuestionId(), result.targetQuestionId(),
                result.movedAnswers(), result.movedComments(), result.movedVotes(), result.droppedVotes(),
                result.alreadyMerged());
    }

    /**
     * 候选置 MERGED。条件更新失败说明别的教师先处置了：并发合并的等价结果直接接受，
     * 并发忽略则回滚整个事务——问题其实已经合并，候选却标着「已忽略」会自相矛盾。
     */
    private void markHandled(DuplicateCandidate candidate, long operatorId) {
        if (candidates.markMerged(candidate.id(), operatorId, clock.instant()) > 0) {
            return;
        }
        DuplicateCandidate latest = candidates.findById(candidate.id())
                .orElseThrow(() -> new NotFoundException("DIS-3003", "重复候选不存在"));
        if (!latest.merged()) {
            throw new ConflictException("DIS-1012", "该候选已被其他教师忽略，本次合并没有生效");
        }
    }

    private DuplicateCandidate load(long courseId, long candidateId) {
        return candidates.findById(candidateId)
                .filter(item -> item.belongsTo(courseId))
                .orElseThrow(() -> new NotFoundException("DIS-3003", "重复候选不存在"));
    }

    /** 候选按「源 ID 小于目标 ID」存储，这里按同一口径反查，不依赖请求的合并方向。 */
    private DuplicateCandidate loadPair(long courseId, long questionId, long otherQuestionId) {
        return candidates.find(courseId, Math.min(questionId, otherQuestionId),
                        Math.max(questionId, otherQuestionId))
                .orElseThrow(() -> new NotFoundException("DIS-3003", "该问题对没有待处理的重复候选"));
    }

    private static DuplicateCandidateView toView(DuplicateCandidate candidate, Map<Long, String> titles) {
        return new DuplicateCandidateView(candidate.id(), candidate.courseId(),
                candidate.sourceQuestionId(), titles.getOrDefault(candidate.sourceQuestionId(), MISSING_TITLE),
                candidate.targetQuestionId(), titles.getOrDefault(candidate.targetQuestionId(), MISSING_TITLE),
                candidate.similarity(), candidate.sharedTags(), candidate.status().name(),
                candidate.detectedAt(), candidate.handledAt());
    }
}
