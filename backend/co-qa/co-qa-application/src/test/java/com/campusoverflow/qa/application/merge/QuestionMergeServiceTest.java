package com.campusoverflow.qa.application.merge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.qa.api.MergeQuestionsApi.MergeQuestionsCommand;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeResult;
import com.campusoverflow.qa.api.event.QuestionMergedEvent;
import com.campusoverflow.qa.application.fake.QaTestFixtures.CountingCache;
import com.campusoverflow.qa.application.fake.QaTestFixtures.InMemoryQuestionMerges;
import com.campusoverflow.qa.application.fake.QaTestFixtures.InMemoryQuestions;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingAudit;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingEvents;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingTags;
import com.campusoverflow.qa.domain.MarkdownBody;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.Tags;
import com.campusoverflow.qa.domain.Title;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 合并用例编排：迁移统计、事件契约、留痕、幂等与权限前置失败时不产生副作用。 */
class QuestionMergeServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T02:00:00Z");
    private static final long OPERATOR = 9L;

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryQuestions questions = new InMemoryQuestions();
    private final InMemoryQuestionMerges merges = new InMemoryQuestionMerges();
    private final FakeMergePort port = new FakeMergePort();
    private final RecordingTags tags = new RecordingTags();
    private final RecordingEvents events = new RecordingEvents();
    private final CountingCache cache = new CountingCache();
    private final RecordingAudit audit = new RecordingAudit();
    private final QuestionMergeService service =
            new QuestionMergeService(questions, merges, port, tags, events, cache, audit, clock);

    private long sourceId;
    private long targetId;

    @BeforeEach
    void setUp() {
        Question source = questions.save(Question.post(1L, 100L,
                new Title("红黑树插入后为什么必须旋转？"), MarkdownBody.ofQuestion("变色为什么不够？"),
                Tags.of(List.of("数据结构", "算法")), NOW));
        Question target = questions.save(Question.post(2L, 100L,
                new Title("红黑树插入后必须旋转的原因是什么？"), MarkdownBody.ofQuestion("希望从黑高角度解释。"),
                Tags.of(List.of("数据结构")), NOW));
        sourceId = source.id();
        targetId = target.id();
    }

    @Test
    @DisplayName("正常合并：按序迁移、写留痕、发事件、清缓存，并调整标签统计")
    void mergesInOrderAndRecordsTrace() {
        MergeResult result = service.merge(command("与 #" + targetId + " 重复，回答更完整"));

        assertThat(result.alreadyMerged()).isFalse();
        assertThat(result.sourceQuestionId()).isEqualTo(sourceId);
        assertThat(result.targetQuestionId()).isEqualTo(targetId);
        assertThat(result.movedAnswers()).isEqualTo(3);
        assertThat(result.movedComments()).isEqualTo(5);
        assertThat(result.movedVotes()).isEqualTo(7);
        assertThat(result.droppedVotes()).isEqualTo(1);

        assertThat(port.calls).containsExactly("answers", "comments", "votes", "tags",
                "counters:" + targetId, "markMerged", "counters:" + sourceId);
        assertThat(port.addedTagCalls).containsExactly(List.of("算法"));

        assertThat(questions.findById(sourceId).orElseThrow().mergedInto()).isEqualTo(targetId);
        assertThat(merges.size()).isEqualTo(1);

        List<QuestionMergedEvent> published = events.ofType(QuestionMergedEvent.class);
        assertThat(published).hasSize(1);
        assertThat(published.get(0).sourceQuestionId()).isEqualTo(sourceId);
        assertThat(published.get(0).targetQuestionId()).isEqualTo(targetId);
        assertThat(published.get(0).sourceAuthorId()).isEqualTo(1L);
        assertThat(published.get(0).targetAuthorId()).isEqualTo(2L);
        assertThat(published.get(0).mergedBy()).isEqualTo(OPERATOR);
        assertThat(published.get(0).droppedVotes()).isEqualTo(1);

        assertThat(audit.actions).containsExactly("QUESTION_MERGED");
        assertThat(cache.invalidations).isEqualTo(1);
        // 两题共有的标签净变化为 0；只属于源题的标签 -1
        assertThat(tags.netDeltaOf("数据结构")).isEqualTo(-1);
        assertThat(tags.netDeltaOf("算法")).isZero();
    }

    @Test
    @DisplayName("重复调用是幂等：返回首次统计，不再迁移、不再发事件")
    void secondCallIsIdempotent() {
        service.merge(command("与 #" + targetId + " 重复，回答更完整"));

        MergeResult again = service.merge(command("再次点击合并"));

        assertThat(again.alreadyMerged()).isTrue();
        assertThat(again.movedAnswers()).isEqualTo(3);
        assertThat(port.calls).filteredOn("answers"::equals).hasSize(1);
        assertThat(events.ofType(QuestionMergedEvent.class)).hasSize(1);
        assertThat(merges.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("源题有开放悬赏：直接拒绝，且不产生任何迁移副作用")
    void rejectsSourceWithOpenBountyBeforeTouchingData() {
        assertThatThrownBy(() -> service.merge(new MergeQuestionsCommand(sourceId, targetId, OPERATOR,
                "重复问题合并", true, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("悬赏");

        assertThat(port.calls).isEmpty();
        assertThat(events.published).isEmpty();
        assertThat(merges.size()).isZero();
    }

    @Test
    @DisplayName("合并原因必填：空白原因直接拒绝")
    void requiresReason() {
        assertThatThrownBy(() -> service.merge(new MergeQuestionsCommand(sourceId, targetId, OPERATOR,
                "   ", false, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("合并原因");

        assertThat(port.calls).isEmpty();
    }

    @Test
    @DisplayName("目标问题不存在：404，且不写留痕")
    void rejectsMissingTarget() {
        assertThatThrownBy(() -> service.merge(new MergeQuestionsCommand(sourceId, 9999L, OPERATOR,
                "重复问题合并", false, null)))
                .isInstanceOf(NotFoundException.class);

        assertThat(merges.size()).isZero();
    }

    private MergeQuestionsCommand command(String reason) {
        return new MergeQuestionsCommand(sourceId, targetId, OPERATOR, reason, false, 42L);
    }

    /** 手写端口替身：记录调用顺序，返回固定的迁移统计。 */
    private static final class FakeMergePort implements QuestionMergePort {
        final List<String> calls = new ArrayList<>();
        final List<List<String>> addedTagCalls = new ArrayList<>();

        @Override
        public int moveAnswers(long sourceQuestionId, long targetQuestionId) {
            calls.add("answers");
            return 3;
        }

        @Override
        public int moveComments(long sourceQuestionId, long targetQuestionId) {
            calls.add("comments");
            return 5;
        }

        @Override
        public VoteMove moveQuestionVotes(long sourceQuestionId, long targetQuestionId, Instant now) {
            calls.add("votes");
            return new VoteMove(7, 1);
        }

        @Override
        public void addQuestionTags(long targetQuestionId, List<String> tagNames) {
            calls.add("tags");
            addedTagCalls.add(List.copyOf(tagNames));
        }

        @Override
        public void markMerged(long sourceQuestionId, long targetQuestionId, Instant now) {
            calls.add("markMerged");
        }

        @Override
        public void recomputeQuestionCounters(long questionId) {
            calls.add("counters:" + questionId);
        }
    }
}
