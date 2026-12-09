package com.campusoverflow.reputation.application;

import com.campusoverflow.identity.api.event.UserRegisteredEvent;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.qa.api.event.AnswerAcceptedEvent;
import com.campusoverflow.qa.api.event.ContentModerationAppliedEvent;
import com.campusoverflow.qa.api.event.AnswerEndorsedEvent;
import com.campusoverflow.qa.api.event.AnswerEndorsementRevokedEvent;
import com.campusoverflow.qa.api.event.AnswerSubmittedEvent;
import com.campusoverflow.qa.api.event.AnswerUnacceptedEvent;
import com.campusoverflow.qa.api.event.VoteCastEvent;
import com.campusoverflow.reputation.domain.BadgePolicy;
import com.campusoverflow.reputation.domain.BadgeType;
import com.campusoverflow.reputation.domain.CourseContribution;
import com.campusoverflow.reputation.domain.CourseContributionRepository;
import com.campusoverflow.reputation.domain.LedgerEntry;
import com.campusoverflow.reputation.domain.LedgerRepository;
import com.campusoverflow.reputation.domain.ReputationAccount;
import com.campusoverflow.reputation.domain.ReputationAccountRepository;
import com.campusoverflow.reputation.domain.ReputationReason;
import com.campusoverflow.reputation.domain.ReputationRulebook;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 订阅上游上下文的集成事件（由 OutboxRelay 在事务提交后投递，至少一次语义）。
 * 每个处理器运行在自己的事务中，并通过账本唯一键 / 徽章存在性检查实现幂等。
 * B07：记账/冲正成功且问题关联课程时，同事务追加一行课程贡献流水（幂等键 event_id）。
 */
@Component
public class ReputationEventHandlers {

    private final ReputationAccountRepository accounts;
    private final LedgerRepository ledger;
    private final ReputationLedgerService ledgerService;
    private final BadgeService badges;
    private final BountyService bounties;
    private final Clock clock;
    private final PointsRecoveryRecorder recovery;
    private final QaQueryApi qa;
    private final CourseContributionRepository contributions;

    @Autowired
    public ReputationEventHandlers(ReputationAccountRepository accounts, LedgerRepository ledger,
                                   ReputationLedgerService ledgerService, BadgeService badges,
                                   BountyService bounties, Clock clock, PointsRecoveryRecorder recovery,
                                   QaQueryApi qa, CourseContributionRepository contributions) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.ledgerService = ledgerService;
        this.badges = badges;
        this.bounties = bounties;
        this.clock = clock;
        this.recovery = recovery;
        this.qa = qa;
        this.contributions = contributions;
    }

    /** 兼容既有单元测试：显式提供待追回记录，不启用课程贡献流水。 */
    public ReputationEventHandlers(ReputationAccountRepository accounts, LedgerRepository ledger,
                                   ReputationLedgerService ledgerService, BadgeService badges,
                                   BountyService bounties, Clock clock, PointsRecoveryRecorder recovery) {
        this(accounts, ledger, ledgerService, badges, bounties, clock, recovery, null, null);
    }

    /** 兼容既有单元测试：不启用待追回记录与课程贡献流水。 */
    public ReputationEventHandlers(ReputationAccountRepository accounts, LedgerRepository ledger,
                                   ReputationLedgerService ledgerService, BadgeService badges,
                                   BountyService bounties, Clock clock) {
        this(accounts, ledger, ledgerService, badges, bounties, clock, (userId, amount, eventId) -> { },
                null, null);
    }

    @EventListener
    @Transactional
    public void on(UserRegisteredEvent e) {
        if (accounts.findByUserId(e.userId()).isPresent()) {
            return;
        }
        accounts.save(ReputationAccount.open(e.userId(), ReputationRulebook.initialPoints(e.role())));
    }

    /** 场景 R-2 的异步后半段：采纳 → 回答者 +15 → 徽章 → 悬赏结算。 */
    @EventListener
    @Transactional
    public void on(AnswerAcceptedEvent e) {
        int delta = ReputationRulebook.acceptedDelta(e.answerAuthorId(), e.questionAuthorId());
        boolean recorded = ledgerService.record(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ACCEPTED,
                delta, "ANSWER", e.answerId());
        if (recorded) {
            long acceptedCount = ledger.countByUserAndReason(e.answerAuthorId(), ReputationReason.ANSWER_ACCEPTED);
            BadgePolicy.forAcceptedCount(acceptedCount).forEach(b -> badges.grant(e.answerAuthorId(), b));
        }
        bounties.settleOnAccept(e.questionId(), e.answerId(), e.answerAuthorId(), e.eventId());
        recordContribution(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ACCEPTED, delta,
                e.questionId(), recorded);
    }

    @EventListener
    @Transactional
    public void on(VoteCastEvent e) {
        int rawDelta = ReputationRulebook.voteDelta(e.oldValue(), e.newValue());
        if (rawDelta == 0) {
            return;
        }
        ReputationReason reason = "QUESTION".equals(e.targetType())
                ? ReputationReason.QUESTION_VOTE : ReputationReason.ANSWER_VOTE;
        int delta = rawDelta;
        if (rawDelta > 0) {
            Instant since = clock.instant().atZone(ZoneOffset.UTC).toLocalDate()
                    .atStartOfDay(ZoneOffset.UTC).toInstant();
            delta = ReputationRulebook.applyDailyCap(rawDelta,
                    ledger.sumPositiveVoteDeltaSince(e.targetAuthorId(), since));
        }
        boolean recorded = ledgerService.record(e.targetAuthorId(), e.eventId(), reason, delta, e.targetType(),
                e.targetId());
        recordContribution(e.targetAuthorId(), e.eventId(), reason, delta, e.questionId(), recorded);
    }

    @EventListener
    @Transactional
    public void on(AnswerSubmittedEvent e) {
        badges.grant(e.answerAuthorId(), BadgeType.FIRST_ANSWER);
    }

    /** 教师认证：历史成就徽章 + 5 积分（积分走 POINTS 币种，不影响声誉）。 */
    @EventListener
    @Transactional
    public void on(AnswerEndorsedEvent e) {
        boolean recorded = ledgerService.record(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ENDORSED,
                ReputationRulebook.ENDORSEMENT_POINTS, "ANSWER", e.answerId());
        badges.grant(e.answerAuthorId(), BadgeType.TEACHER_ENDORSED);
        recordContribution(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ENDORSED,
                ReputationRulebook.ENDORSEMENT_POINTS, e.questionId(), recorded);
    }

    /** 撤销采纳：冲正 +15 声誉，只追加相反流水；徽章不撤回（D4）。 */
    @EventListener
    @Transactional
    public void on(AnswerUnacceptedEvent e) {
        int originalDelta = ReputationRulebook.acceptedDelta(e.answerAuthorId(), e.questionAuthorId());
        boolean reversed = ledgerService.reverse(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ACCEPTED,
                "ANSWER", e.answerId());
        recordContribution(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ACCEPTED,
                ReputationRulebook.reversalDelta(originalDelta), e.questionId(), reversed);
    }

    /** 撤销认证：冲正 +5 积分；积分已花费产生负余额时登记待追回（B06 正式建表）。 */
    @EventListener
    @Transactional
    public void on(AnswerEndorsementRevokedEvent e) {
        boolean reversed = ledgerService.reverse(e.answerAuthorId(), e.eventId(),
                ReputationReason.ANSWER_ENDORSED, "ANSWER", e.answerId());
        if (reversed) {
            accounts.findByUserId(e.answerAuthorId())
                    .filter(account -> account.pendingRecovery() > 0)
                    .ifPresent(account -> recovery.ensurePending(account.userId(), account.pendingRecovery(),
                            e.eventId()));
        }
        recordContribution(e.answerAuthorId(), e.eventId(), ReputationReason.ANSWER_ENDORSED,
                ReputationRulebook.reversalDelta(ReputationRulebook.ENDORSEMENT_POINTS), e.questionId(), reversed);
    }

    /** 内容治理隐藏：冲正该内容产生的全部奖励；恢复不重奖。 */
    @EventListener
    @Transactional
    public void on(ContentModerationAppliedEvent e) {
        if (!e.hidden() || !"HIDE".equals(e.action())) {
            return;
        }
        for (LedgerEntry original : ledger.findReversibleByTarget(e.authorId(), e.targetType(), e.targetId())) {
            String reversalEventId = reversalEventId(e.eventId(), original);
            if (!ledgerService.reverseOriginal(e.authorId(), reversalEventId, original)) {
                continue;
            }
            if (original.reason().isPoints()) {
                accounts.findByUserId(e.authorId())
                        .filter(account -> account.pendingRecovery() > 0)
                        .ifPresent(account -> recovery.ensurePending(account.userId(), account.pendingRecovery(),
                                reversalEventId));
            }
            recordContribution(e.authorId(), reversalEventId, original.reason(),
                    ReputationRulebook.reversalDelta(original.delta()), e.questionId(), true);
        }
    }

    private static String reversalEventId(String sourceEventId, LedgerEntry original) {
        String raw = sourceEventId + ":rev:" + original.id();
        return raw.length() <= 64 ? raw : Integer.toHexString(raw.hashCode());
    }

    /** 课程贡献流水：仅在记账/冲正确实发生且问题关联课程时追加（与主账本同事务）。 */
    private void recordContribution(long userId, String eventId, ReputationReason reason, int delta,
                                    long questionId, boolean recorded) {
        if (!recorded || contributions == null || qa == null || delta == 0) {
            return;
        }
        Long courseId = qa.findQuestion(questionId).map(QuestionRef::courseId).orElse(null);
        if (courseId != null) {
            contributions.append(CourseContribution.of(userId, courseId, eventId, reason, delta, clock.instant()));
        }
    }
}
