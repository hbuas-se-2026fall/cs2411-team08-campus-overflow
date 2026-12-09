package com.campusoverflow.qa.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.qa.api.event.ContentModerationAppliedEvent;
import com.campusoverflow.qa.api.event.ContentModerationRequestedEvent;
import com.campusoverflow.qa.application.fake.QaTestFixtures.CountingCache;
import com.campusoverflow.qa.application.fake.QaTestFixtures.InMemoryAnswers;
import com.campusoverflow.qa.application.fake.QaTestFixtures.InMemoryQuestions;
import com.campusoverflow.qa.application.fake.QaTestFixtures.OutboxLikeEvents;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingAudit;
import com.campusoverflow.qa.application.fake.QaTestFixtures.RecordingEvents;
import com.campusoverflow.qa.domain.Answer;
import com.campusoverflow.qa.domain.MarkdownBody;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.Tags;
import com.campusoverflow.qa.domain.Title;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ContentModerationHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    private final InMemoryQuestions questions = new InMemoryQuestions();
    private final InMemoryAnswers answers = new InMemoryAnswers();
    private final RecordingEvents events = new RecordingEvents();
    private final CountingCache cache = new CountingCache();
    private final RecordingAudit audit = new RecordingAudit();
    private final Set<String> processed = new HashSet<>();

    private final ContentModerationHandler handler = new ContentModerationHandler(questions, answers,
            (eventId, consumer) -> processed.add(consumer + ":" + eventId), events, cache, audit,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private Question newQuestion() {
        return questions.save(Question.post(1, 10L, new Title("为什么需要内容治理审核"),
                MarkdownBody.ofQuestion("这是一个需要治理的问题正文"), Tags.of(List.of("治理")), NOW));
    }

    @Test
    void hidingQuestionPublishesAppliedEventAndMarksContentHidden() {
        Question question = newQuestion();
        ContentModerationRequestedEvent event = new ContentModerationRequestedEvent("m1", NOW,
                "QUESTION", question.id(), "HIDE", 3, 9);

        handler.on(event);

        assertThat(questions.findById(question.id()).orElseThrow().isModerationHidden()).isTrue();
        assertThat(questions.findById(question.id()).orElseThrow().moderationHiddenBy()).isEqualTo(9);
        assertThat(questions.findById(question.id()).orElseThrow().moderationReason()).isEqualTo("REVIEW:3");
        List<ContentModerationAppliedEvent> applied = events.ofType(ContentModerationAppliedEvent.class);
        assertThat(applied).hasSize(1);
        assertThat(applied.get(0).targetType()).isEqualTo("QUESTION");
        assertThat(applied.get(0).authorId()).isEqualTo(1);
        assertThat(applied.get(0).hidden()).isTrue();
        // 结果事件 ID 必须独立于请求事件 ID，否则会与请求事件撞 outbox 唯一键
        assertThat(applied.get(0).eventId()).isEqualTo("m1:applied");
        assertThat(cache.invalidations).isEqualTo(1);
        assertThat(audit.actions).contains("CONTENT_HIDDEN");
    }

    /**
     * B10-4 端到端缺陷的回归防线：请求事件已占用 outbox 的 eventId 时，
     * 结果事件必须另取 ID，否则会撞唯一键并让整个消费事务回滚。
     */
    @Test
    void appliedEventDoesNotCollideWithRequestEventAlreadyInOutbox() {
        Question question = newQuestion();
        OutboxLikeEvents outbox = new OutboxLikeEvents().alreadyStored("moderation:6:HIDE:2");
        Set<String> seen = new HashSet<>();
        ContentModerationHandler outboxAware = new ContentModerationHandler(questions, answers,
                (eventId, consumer) -> seen.add(consumer + ":" + eventId), outbox, cache, audit,
                Clock.fixed(NOW, ZoneOffset.UTC));

        outboxAware.on(new ContentModerationRequestedEvent("moderation:6:HIDE:2", NOW,
                "QUESTION", question.id(), "HIDE", 6, 9));

        assertThat(outbox.published).hasSize(1);
        assertThat(outbox.published.get(0).eventId()).isNotEqualTo("moderation:6:HIDE:2");
        assertThat(outbox.ofType(ContentModerationAppliedEvent.class)).hasSize(1);
    }

    @Test
    void moderateKeepOnlyRecordsAuditWithoutHidingOrPublishing() {
        Question question = newQuestion();

        handler.on(new ContentModerationRequestedEvent("k1", NOW, "QUESTION", question.id(),
                "MODERATE_KEEP", 8, 9));

        assertThat(questions.findById(question.id()).orElseThrow().isModerationHidden()).isFalse();
        assertThat(events.published).isEmpty();
        assertThat(audit.actions).containsExactly("MODERATION_KEEP");
        assertThat(cache.invalidations).isZero();
    }

    @Test
    void missingTargetIsSkippedWithoutPublishingOrAuditing() {
        handler.on(new ContentModerationRequestedEvent("x1", NOW, "QUESTION", 999, "HIDE", 8, 9));

        assertThat(events.published).isEmpty();
        assertThat(audit.actions).isEmpty();
        assertThat(cache.invalidations).isZero();
    }

    @Test
    void hidingAnAlreadyHiddenQuestionPublishesOnlyOnce() {
        Question question = newQuestion();
        handler.on(new ContentModerationRequestedEvent("h1", NOW, "QUESTION", question.id(), "HIDE", 3, 9));

        handler.on(new ContentModerationRequestedEvent("h2", NOW, "QUESTION", question.id(), "HIDE", 4, 9));

        assertThat(events.ofType(ContentModerationAppliedEvent.class)).hasSize(1);
        assertThat(cache.invalidations).isEqualTo(1);
    }

    @Test
    void restoringContentThatIsNotHiddenPublishesNothing() {
        Question question = newQuestion();

        handler.on(new ContentModerationRequestedEvent("r1", NOW, "QUESTION", question.id(),
                "RESTORE", 3, 9));

        assertThat(events.published).isEmpty();
        assertThat(audit.actions).isEmpty();
    }

    @Test
    void unsupportedActionIsRejected() {
        Question question = newQuestion();

        assertThatThrownBy(() -> handler.on(new ContentModerationRequestedEvent("u1", NOW,
                "QUESTION", question.id(), "ARCHIVE", 3, 9)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ARCHIVE");
    }

    @Test
    void unsupportedTargetTypeIsRejected() {
        assertThatThrownBy(() -> handler.on(new ContentModerationRequestedEvent("u2", NOW,
                "COMMENT", 1, "HIDE", 3, 9)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("COMMENT");
    }

    @Test
    void duplicateEventDoesNotApplyTwice() {
        Question question = newQuestion();
        ContentModerationRequestedEvent event = new ContentModerationRequestedEvent("m2", NOW,
                "QUESTION", question.id(), "HIDE", 3, 9);

        handler.on(event);
        handler.on(event);

        assertThat(events.ofType(ContentModerationAppliedEvent.class)).hasSize(1);
        assertThat(cache.invalidations).isEqualTo(1);
    }

    @Test
    void restoringAnswerMakesItVisibleAgain() {
        Question question = newQuestion();
        Answer answer = answers.save(Answer.submit(question, 2, MarkdownBody.ofAnswer("这是一个回答正文"), NOW));
        handler.on(new ContentModerationRequestedEvent("m3", NOW, "ANSWER", answer.id(), "HIDE", 4, 9));

        handler.on(new ContentModerationRequestedEvent("m4", NOW, "ANSWER", answer.id(), "RESTORE", 4, 9));

        assertThat(answers.findById(answer.id()).orElseThrow().isModerationHidden()).isFalse();
        List<ContentModerationAppliedEvent> applied = events.ofType(ContentModerationAppliedEvent.class);
        assertThat(applied).hasSize(2);
        assertThat(applied.get(1).hidden()).isFalse();
        assertThat(applied.get(1).questionId()).isEqualTo(question.id());
        assertThat(audit.actions).containsExactly("CONTENT_HIDDEN", "CONTENT_RESTORED");
    }
}
