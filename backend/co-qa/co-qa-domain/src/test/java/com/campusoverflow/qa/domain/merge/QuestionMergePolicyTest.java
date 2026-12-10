package com.campusoverflow.qa.domain.merge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.qa.domain.MarkdownBody;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.QuestionStatus;
import com.campusoverflow.qa.domain.Tags;
import com.campusoverflow.qa.domain.Title;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 合并规则：同课程、源题无采纳/无悬赏、不可改嫁；标签合并目标优先。 */
class QuestionMergePolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-10T02:00:00Z");

    private final QuestionMergePolicy policy = new QuestionMergePolicy();

    @Test
    @DisplayName("同课程合并：目标标签优先，源标签按顺序补空位")
    void mergesTagsTargetFirst() {
        Question target = question(18, 100L, "数据结构", "红黑树");
        Question source = question(12, 100L, "数据结构", "算法", "面试");

        MergePlan plan = policy.plan(source, target, false);

        assertThat(plan.alreadyMerged()).isFalse();
        assertThat(plan.sourceQuestionId()).isEqualTo(12);
        assertThat(plan.targetQuestionId()).isEqualTo(18);
        assertThat(plan.addedTags()).containsExactly("算法", "面试");
    }

    @Test
    @DisplayName("目标标签已满 5 个：源标签不再并入，超出部分丢弃")
    void dropsTagsWhenTargetIsFull() {
        Question target = question(18, 100L, "数据结构", "算法", "图论", "动态规划", "字符串");
        Question source = question(12, 100L, "数据结构", "面试");

        MergePlan plan = policy.plan(source, target, false);

        assertThat(plan.addedTags()).isEmpty();
    }

    @Test
    @DisplayName("跨课程不能合并")
    void rejectsCrossCourse() {
        Question target = question(18, 100L, "数据结构");
        Question source = question(12, 200L, "数据结构");

        assertThatThrownBy(() -> policy.plan(source, target, false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("同一课程");
    }

    @Test
    @DisplayName("不能合并到自身")
    void rejectsSameQuestion() {
        Question source = question(12, 100L, "数据结构");

        assertThatThrownBy(() -> policy.plan(source, source, false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("自身");
    }

    @Test
    @DisplayName("源题已有采纳答案：要求先取消采纳，避免把已采纳关系搬走")
    void rejectsSourceWithAcceptedAnswer() {
        Question source = accepted(12, 100L, 99L);
        Question target = question(18, 100L, "数据结构");

        assertThatThrownBy(() -> policy.plan(source, target, false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("采纳");
    }

    @Test
    @DisplayName("目标题已有采纳答案允许合并：只是追加回答，不动目标的采纳引用")
    void allowsTargetWithAcceptedAnswer() {
        Question source = question(12, 100L, "算法");
        Question target = accepted(18, 100L, 99L);

        MergePlan plan = policy.plan(source, target, false);

        assertThat(plan.alreadyMerged()).isFalse();
        assertThat(plan.addedTags()).containsExactly("算法");
    }

    @Test
    @DisplayName("源题有进行中的悬赏：要求先结算或关闭")
    void rejectsSourceWithOpenBounty() {
        Question source = question(12, 100L, "数据结构");
        Question target = question(18, 100L, "数据结构");

        assertThatThrownBy(() -> policy.plan(source, target, true))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("悬赏");
    }

    @Test
    @DisplayName("已合并到同一目标是幂等，返回 alreadyMerged")
    void alreadyMergedToSameTargetIsIdempotent() {
        Question source = merged(12, 100L, 18L);
        Question target = question(18, 100L, "数据结构");

        MergePlan plan = policy.plan(source, target, false);

        assertThat(plan.alreadyMerged()).isTrue();
        assertThat(plan.addedTags()).isEmpty();
    }

    @Test
    @DisplayName("已合并到别的问题：合并不可逆，拒绝改嫁")
    void rejectsMergeToAnotherTarget() {
        Question source = merged(12, 100L, 15L);
        Question target = question(18, 100L, "数据结构");

        assertThatThrownBy(() -> policy.plan(source, target, false))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("已合并");
    }

    @Test
    @DisplayName("目标题已治理隐藏：不可作为合并目标")
    void rejectsHiddenTarget() {
        Question source = question(12, 100L, "数据结构");
        Question target = hidden(18, 100L);

        assertThatThrownBy(() -> policy.plan(source, target, false))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("不可参与合并");
    }

    @Test
    @DisplayName("合并标记落地：写 merged_into、软删并置 DELETED")
    void markMergedSoftDeletesAndPointsToTarget() {
        Question source = question(12, 100L, "数据结构");

        source.markMerged(18L, NOW);

        assertThat(source.mergedInto()).isEqualTo(18L);
        assertThat(source.deletedAt()).isEqualTo(NOW);
        assertThat(source.status()).isEqualTo(QuestionStatus.DELETED);
        assertThat(source.updatedAt()).isEqualTo(NOW);
        assertThatThrownBy(() -> source.markMerged(20L, NOW))
                .isInstanceOf(ConflictException.class);
    }

    // ---------- 夹具 ----------

    private static Question question(long id, Long courseId, String... tags) {
        Question q = Question.post(1L, courseId, new Title("红黑树插入后为什么必须旋转？"),
                MarkdownBody.ofQuestion("变色为什么不够？希望有直观解释。"), Tags.of(List.of(tags)), NOW);
        q.assignId(id);
        return q;
    }

    private static Question accepted(long id, Long courseId, long answerId) {
        return Question.reconstitute(id, 1L, courseId, new Title("红黑树插入后为什么必须旋转？"),
                MarkdownBody.ofQuestion("变色为什么不够？希望有直观解释。"), Tags.of(List.of("数据结构")),
                answerId, 0, 1, 0, NOW, NOW, null, 0);
    }

    private static Question merged(long id, Long courseId, long targetId) {
        return Question.reconstitute(id, 1L, courseId, new Title("红黑树插入后为什么必须旋转？"),
                MarkdownBody.ofQuestion("变色为什么不够？希望有直观解释。"), Tags.of(List.of("数据结构")),
                null, QuestionStatus.DELETED, 0, 0, 0, NOW, NOW, NOW, false, null, 0, null, targetId, 0);
    }

    private static Question hidden(long id, Long courseId) {
        return Question.reconstitute(id, 1L, courseId, new Title("红黑树插入后为什么必须旋转？"),
                MarkdownBody.ofQuestion("变色为什么不够？希望有直观解释。"), Tags.of(List.of("数据结构")),
                null, QuestionStatus.OPEN, 0, 0, 0, NOW, NOW, null, true, NOW, 9L, "广告", 0);
    }
}
