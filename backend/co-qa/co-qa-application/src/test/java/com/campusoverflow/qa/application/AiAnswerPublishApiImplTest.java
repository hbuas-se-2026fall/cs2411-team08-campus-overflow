package com.campusoverflow.qa.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.qa.api.AiAnswerOrigin;
import com.campusoverflow.qa.api.AiAnswerPublishCommand;
import com.campusoverflow.qa.api.event.AnswerSubmittedEvent;
import com.campusoverflow.qa.application.fake.QaTestFixtures.CountingCache;
import com.campusoverflow.qa.application.fake.QaTestFixtures.InMemoryAnswers;
import com.campusoverflow.qa.application.fake.QaTestFixtures.InMemoryQuestions;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingAudit;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingEvents;
import com.campusoverflow.qa.domain.Answer;
import com.campusoverflow.qa.domain.AnswerSource;
import com.campusoverflow.qa.domain.MarkdownBody;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.Tags;
import com.campusoverflow.qa.domain.Title;
import com.campusoverflow.shared.domain.NotFoundException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** B14-1：发布用例只做来源映射，其余副作用（计数/事件/缓存/审计）与普通发布一致。 */
class AiAnswerPublishApiImplTest {

    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
    private static final long TEACHER = 9L;

    private final InMemoryQuestions questions = new InMemoryQuestions();
    private final InMemoryAnswers answers = new InMemoryAnswers();
    private final RecordingEvents events = new RecordingEvents();
    private final CountingCache cache = new CountingCache();
    private final RecordingAudit audit = new RecordingAudit();
    private final AiAnswerPublishApiImpl api = new AiAnswerPublishApiImpl(questions, answers, events, cache, audit);

    private long questionId;

    @BeforeEach
    void setUp() {
        Question question = questions.save(Question.post(1L, 100L, new Title("红黑树插入后为什么必须旋转？"),
                MarkdownBody.ofQuestion("变色为什么不够？希望有直观解释。"),
                Tags.of(List.of("数据结构", "红黑树")), NOW));
        questionId = question.id();
    }

    @Test
    @DisplayName("草稿原文未改：来源为 AI（进 AI 参考区），计数/事件/缓存/审计照常")
    void publishesUnchangedDraftAsAiSource() {
        long answerId = api.publish(new AiAnswerPublishCommand(questionId, TEACHER, "模型原文",
                5L, AiAnswerOrigin.DRAFT_UNCHANGED, NOW));

        Answer stored = answers.findById(answerId).orElseThrow();
        assertThat(stored.source()).isEqualTo(AnswerSource.AI);
        assertThat(stored.authorId()).isEqualTo(TEACHER);
        assertThat(questions.answerCountDeltas).containsEntry(questionId, 1);
        assertThat(events.ofType(AnswerSubmittedEvent.class)).hasSize(1);
        assertThat(cache.invalidations).isEqualTo(1);
        assertThat(audit.actions).containsExactly("AI_ANSWER_PUBLISHED");
    }

    @Test
    @DisplayName("教师改过正文：来源为 AI_ASSISTED（进普通回答列表）")
    void publishesReviewerEditedDraftAsAiAssisted() {
        long answerId = api.publish(new AiAnswerPublishCommand(questionId, TEACHER, "教师修订后的正文",
                5L, AiAnswerOrigin.REVIEWER_EDITED, NOW));

        assertThat(answers.findById(answerId).orElseThrow().source()).isEqualTo(AnswerSource.AI_ASSISTED);
        assertThat(events.ofType(AnswerSubmittedEvent.class)).hasSize(1);
    }

    @Test
    void missingQuestionIsNotFound() {
        assertThatThrownBy(() -> api.publish(new AiAnswerPublishCommand(999L, TEACHER, "正文",
                5L, AiAnswerOrigin.DRAFT_UNCHANGED, NOW)))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("问题不存在");
        assertThat(events.published).isEmpty();
        assertThat(cache.invalidations).isZero();
    }
}
