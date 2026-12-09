package com.campusoverflow.ai.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReviewTaskTest {

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(60);

    private static ReviewTask draftTask() {
        return ReviewTask.open(1, 20, 10, 7L, 5L, ReviewTaskReason.AI_DRAFT, NOW);
    }

    @Test
    void openTaskHasDefaultsAndDerivedPriority() {
        ReviewTask t = draftTask();
        assertThat(t.status()).isEqualTo(ReviewTaskStatus.OPEN);
        assertThat(t.status().isOpen()).isTrue();
        assertThat(t.assigneeId()).isNull();
        assertThat(t.version()).isZero();
        assertThat(t.priority()).isEqualTo(ReviewTaskReason.AI_DRAFT.defaultPriority());
        assertThat(t.resolvedAt()).isNull();
        assertThat(t.createdAt()).isEqualTo(NOW);
        assertThat(t.updatedAt()).isEqualTo(NOW);
        assertThat(t.reason().canPublishAnswer()).isTrue();
        assertThat(ReviewTaskReason.AI_FEEDBACK.canPublishAnswer()).isFalse();
        assertThat(ReviewTaskReason.AI_DRAFT.rejectedStatus()).isEqualTo(ReviewTaskStatus.RESOLVED);
        assertThat(ReviewTaskReason.AI_FEEDBACK.rejectedStatus()).isEqualTo(ReviewTaskStatus.DISMISSED);
        assertThat(ReviewTaskStatus.DISMISSED.isTerminal()).isTrue();
        assertThat(ReviewTaskStatus.WAITING_INFO.isOpen()).isTrue();
    }

    @Test
    void claimApproveBumpVersionAndResolve() {
        ReviewTask t = draftTask();
        t.claim(9L, 0L, LATER);
        assertThat(t.status()).isEqualTo(ReviewTaskStatus.IN_PROGRESS);
        assertThat(t.assigneeId()).isEqualTo(9L);
        assertThat(t.version()).isEqualTo(1L);
        assertThat(t.updatedAt()).isEqualTo(LATER);

        t.approve(9L, 1L, LATER.plusSeconds(10));
        assertThat(t.status()).isEqualTo(ReviewTaskStatus.RESOLVED);
        assertThat(t.version()).isEqualTo(2L);
        assertThat(t.resolvedAt()).isEqualTo(LATER.plusSeconds(10));
    }

    @Test
    void staleExpectedVersionIsRejectedWithConflict() {
        ReviewTask t = draftTask();
        assertThatThrownBy(() -> t.claim(9L, 1L, LATER)).isInstanceOf(ConflictException.class);
        t.claim(9L, 0L, LATER);
        assertThatThrownBy(() -> t.approve(9L, 0L, LATER)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> t.reject(9L, 0L, "证据不足", LATER)).isInstanceOf(ConflictException.class);
    }

    @Test
    void onlyAssigneeAndCorrectStateCanAct() {
        ReviewTask t = draftTask();
        assertThatThrownBy(() -> t.approve(9L, 0L, LATER)).isInstanceOf(BusinessRuleException.class);
        t.claim(9L, 0L, LATER);
        assertThatThrownBy(() -> t.approve(8L, 1L, LATER)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> t.claim(9L, 1L, LATER)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void rejectTerminalStateDependsOnReasonAndStoresComment() {
        ReviewTask draft = draftTask();
        draft.claim(9L, 0L, LATER);
        draft.reject(9L, 1L, "引用已过期", LATER);
        assertThat(draft.status()).isEqualTo(ReviewTaskStatus.RESOLVED);
        assertThat(draft.comment()).isEqualTo("引用已过期");
        assertThat(draft.version()).isEqualTo(2L);

        ReviewTask feedback = ReviewTask.open(2, 20, 10, null, 6L, ReviewTaskReason.AI_FEEDBACK, NOW);
        feedback.claim(9L, 0L, LATER);
        feedback.reject(9L, 1L, null, LATER);
        assertThat(feedback.status()).isEqualTo(ReviewTaskStatus.DISMISSED);
        assertThat(feedback.comment()).isNull();
    }

    @Test
    void reconstituteAndValueObjects() {
        ReviewTask t = ReviewTask.reconstitute(3, 21, 11, 8L, 7L, ReviewTaskReason.SOURCE_INVALID,
                20, ReviewTaskStatus.WAITING_INFO, 9L, 4L, "待补充", NOW, LATER, null);
        assertThat(t.id()).isEqualTo(3L);
        assertThat(t.courseId()).isEqualTo(21L);
        assertThat(t.questionId()).isEqualTo(11L);
        assertThat(t.draftId()).isEqualTo(8L);
        assertThat(t.runId()).isEqualTo(7L);
        assertThat(t.comment()).isEqualTo("待补充");
        assertThat(t.version()).isEqualTo(4L);

        ReviewActionRecord action = ReviewActionRecord.of(3, 9, ReviewActionType.APPROVE, "通过", 4, LATER);
        assertThat(action.action()).isEqualTo(ReviewActionType.APPROVE);
        assertThat(action.expectedVersion()).isEqualTo(4L);
        assertThat(action.id()).isZero();
        assertThat(ReviewActionRecord.reconstitute(1, 3, 9, ReviewActionType.CLAIM, null, 4, LATER).id())
                .isEqualTo(1L);

        DraftRevision revision = DraftRevision.record(8, 9, "原文", "修订后", 5001L, LATER);
        assertThat(revision.revisedContent()).isEqualTo("修订后");
        assertThat(revision.publishedAnswerId()).isEqualTo(5001L);
        assertThat(DraftRevision.reconstitute(1, 8, 9, "原文", "修订后", 5001L, LATER).id()).isEqualTo(1L);

        ReviewTaskQuery query = new ReviewTaskQuery(20, ReviewTaskStatus.OPEN, ReviewTaskReason.AI_DRAFT,
                5, LATER);
        assertThat(query.courseId()).isEqualTo(20L);
        assertThat(query.minPriority()).isEqualTo(5);
        assertThat(query.createdBefore()).isEqualTo(LATER);
    }

    @Test
    void badInputRejected() {
        assertThatThrownBy(() -> ReviewTask.open(1, 20, 10, 7L, 5L, null, NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> ReviewTask.open(1, 20, 10, 7L, 5L, ReviewTaskReason.AI_DRAFT, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> ReviewActionRecord.of(1, 9, null, null, 0, NOW))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> DraftRevision.record(1, 9, "", "正文", 1L, NOW))
                .isInstanceOf(BusinessRuleException.class);
        ReviewTask t = draftTask();
        t.claim(9L, 0L, LATER);
        assertThatThrownBy(() -> t.reject(9L, 1L, "x".repeat(2001), LATER))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void requestInfoRequiresClaimThenReopenReturnsToInProgress() {
        ReviewTask t = ReviewTask.open(1, 20, 10, null, null, ReviewTaskReason.REPORT, "REPORT", 99L, NOW);
        assertThat(t.sourceType()).isEqualTo("REPORT");
        assertThat(t.sourceId()).isEqualTo(99L);
        assertThat(t.reason().canPublishAnswer()).isFalse();

        // 未领取不能请求补充
        assertThatThrownBy(() -> t.requestInfo(9L, 0L, "请补充证据", LATER))
                .isInstanceOf(BusinessRuleException.class);
        t.claim(9L, 0L, LATER);
        t.requestInfo(9L, 1L, "请补充证据", LATER.plusSeconds(10));
        assertThat(t.status()).isEqualTo(ReviewTaskStatus.WAITING_INFO);
        assertThat(t.comment()).isEqualTo("请补充证据");
        assertThat(t.version()).isEqualTo(2L);

        // 非领取人不能重新处理
        assertThatThrownBy(() -> t.reopen(8L, 2L, LATER.plusSeconds(20)))
                .isInstanceOf(ForbiddenException.class);
        t.reopen(9L, 2L, LATER.plusSeconds(20));
        assertThat(t.status()).isEqualTo(ReviewTaskStatus.IN_PROGRESS);
        assertThat(t.version()).isEqualTo(3L);
    }

    @Test
    void resolveRequiresAssigneeAndTerminalState() {
        ReviewTask t = ReviewTask.open(1, 20, 10, null, null, ReviewTaskReason.SOURCE_INVALID,
                "ANSWER", 5001L, NOW);
        t.claim(9L, 0L, LATER);
        assertThatThrownBy(() -> t.resolve(9L, 1L, ReviewTaskStatus.OPEN, "维持", LATER))
                .isInstanceOf(BusinessRuleException.class);
        t.resolve(9L, 1L, ReviewTaskStatus.RESOLVED, "确认来源失效，请求隐藏", LATER.plusSeconds(10));
        assertThat(t.status()).isEqualTo(ReviewTaskStatus.RESOLVED);
        assertThat(t.comment()).isEqualTo("确认来源失效，请求隐藏");
        assertThat(t.resolvedAt()).isEqualTo(LATER.plusSeconds(10));
        assertThat(t.version()).isEqualTo(2L);
    }
}
