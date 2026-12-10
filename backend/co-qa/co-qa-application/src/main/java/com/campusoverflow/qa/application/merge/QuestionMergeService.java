package com.campusoverflow.qa.application.merge;

import com.campusoverflow.qa.api.MergeQuestionsApi;
import com.campusoverflow.qa.api.event.QuestionMergedEvent;
import com.campusoverflow.qa.application.port.QuestionListCache;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.QuestionRepository;
import com.campusoverflow.qa.domain.TagRepository;
import com.campusoverflow.qa.domain.merge.MergePlan;
import com.campusoverflow.qa.domain.merge.QuestionMergePolicy;
import com.campusoverflow.qa.domain.merge.QuestionMergeRecord;
import com.campusoverflow.qa.domain.merge.QuestionMergeRepository;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.domain.Guard;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.event.EventIds;
import com.campusoverflow.shared.event.IntegrationEventPublisher;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：把源问题合并进目标问题。
 *
 * <p>顺序说明：先按 id 升序加行锁（避免两个方向的合并互相死锁），策略校验通过后
 * 才做迁移；所有写操作都在同一事务内，任一步失败即回滚，源题仍是未合并状态，可重试。
 *
 * <p>为什么 {@code markMerged} 既改领域对象又走 port 的显式 SQL：领域对象同步状态是为了
 * 返回结果与幂等判断，持久化必须用定向 SQL——若改用 {@code save(question)}，
 * Hibernate 会整行回写，把刚重算过的 score/answer_count 覆盖成旧值。
 */
@Service
public class QuestionMergeService implements MergeQuestionsApi {

    private static final int REASON_MIN = 2;
    private static final int REASON_MAX = 200;

    private final QuestionRepository questions;
    private final QuestionMergeRepository merges;
    private final QuestionMergePort port;
    private final TagRepository tags;
    private final IntegrationEventPublisher events;
    private final QuestionListCache listCache;
    private final AuditTrail audit;
    private final Clock clock;
    private final QuestionMergePolicy policy = new QuestionMergePolicy();

    public QuestionMergeService(QuestionRepository questions, QuestionMergeRepository merges, QuestionMergePort port,
                                TagRepository tags, IntegrationEventPublisher events, QuestionListCache listCache,
                                AuditTrail audit, Clock clock) {
        this.questions = questions;
        this.merges = merges;
        this.port = port;
        this.tags = tags;
        this.events = events;
        this.listCache = listCache;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public MergeResult merge(MergeQuestionsCommand command) {
        String reason = Guard.requireText(command.reason(), REASON_MIN, REASON_MAX, "QA-1041", "合并原因");
        Instant now = clock.instant();

        Question source;
        Question target;
        if (command.sourceQuestionId() <= command.targetQuestionId()) {
            source = lock(command.sourceQuestionId());
            target = lock(command.targetQuestionId());
        } else {
            target = lock(command.targetQuestionId());
            source = lock(command.sourceQuestionId());
        }

        MergePlan plan = policy.plan(source, target, command.sourceHasOpenBounty());
        if (plan.alreadyMerged()) {
            return previousResult(source.id(), target.id());
        }

        int movedAnswers = port.moveAnswers(source.id(), target.id());
        int movedComments = port.moveComments(source.id(), target.id());
        QuestionMergePort.VoteMove votes = port.moveQuestionVotes(source.id(), target.id(), now);
        port.addQuestionTags(target.id(), plan.addedTags());
        port.recomputeQuestionCounters(target.id());
        port.markMerged(source.id(), target.id(), now);
        port.recomputeQuestionCounters(source.id());
        source.markMerged(target.id(), now);

        // 源题退出标签统计（-1），并入目标的源标签补一次（+1）；两题共有的标签净变化为 0
        tags.adjustUsage(source.tags().names(), -1);
        tags.adjustUsage(plan.addedTags(), 1);

        merges.save(new QuestionMergeRecord(source.id(), target.id(), command.candidateId(), movedAnswers,
                movedComments, votes.moved(), votes.dropped(), reason, command.actorId(), now));
        events.publish(new QuestionMergedEvent(EventIds.next(), now, source.id(), target.id(), source.authorId(),
                target.authorId(), command.actorId(), movedAnswers, movedComments, votes.moved(), votes.dropped()));
        listCache.invalidateAll();
        audit.record("QUESTION_MERGED", command.actorId(), "QUESTION", String.valueOf(source.id()),
                "合并到 #" + target.id() + "：" + reason);

        return new MergeResult(source.id(), target.id(), movedAnswers, movedComments, votes.moved(),
                votes.dropped(), false);
    }

    /** 幂等返回：统计取首次合并的结果，避免调用方看到「已合并但零迁移」的误导数据。 */
    private MergeResult previousResult(long sourceId, long targetId) {
        Optional<QuestionMergeRecord> record = merges.findBySourceQuestion(sourceId);
        return record
                .map(r -> new MergeResult(r.sourceQuestionId(), r.targetQuestionId(), r.movedAnswers(),
                        r.movedComments(), r.movedVotes(), r.droppedVotes(), true))
                .orElseGet(() -> new MergeResult(sourceId, targetId, 0, 0, 0, 0, true));
    }

    private Question lock(long questionId) {
        return questions.findByIdForUpdate(questionId)
                .orElseThrow(() -> new NotFoundException("QA-2004", "问题不存在"));
    }
}
