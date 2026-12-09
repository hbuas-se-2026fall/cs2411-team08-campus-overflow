package com.campusoverflow.qa.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModerationStateTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    @Test
    void questionCanBeHiddenAndRestoredWithoutChangingLifecycle() {
        Question question = Question.post(1, 10L, new Title("这是一个治理测试标题"), MarkdownBody.ofQuestion("正文"),
                Tags.of(List.of("治理")), NOW);

        question.hideForModeration(9, "REVIEW:3", NOW);
        assertThat(question.isModerationHidden()).isTrue();
        assertThat(question.status()).isEqualTo(QuestionStatus.OPEN);
        assertThat(question.moderationHiddenBy()).isEqualTo(9);

        question.restoreFromModeration(NOW.plusSeconds(1));
        assertThat(question.isModerationHidden()).isFalse();
        assertThat(question.moderationHiddenAt()).isNull();
        assertThat(question.moderationReason()).isNull();
        assertThat(question.status()).isEqualTo(QuestionStatus.OPEN);
    }

    @Test
    void answerCanBeHiddenAndRestoredWithoutChangingDeletionOrAcceptance() {
        Question question = Question.post(1, 10L, new Title("这是一个治理测试标题"), MarkdownBody.ofQuestion("正文"),
                Tags.of(List.of("治理")), NOW);
        question.assignId(1);
        Answer answer = Answer.submit(question, 2, MarkdownBody.ofAnswer("回答内容"), NOW);

        answer.hideForModeration(9, "REVIEW:4", NOW);
        assertThat(answer.isModerationHidden()).isTrue();
        assertThat(answer.isDeleted()).isFalse();
        assertThat(answer.endorsedBy()).isNull();

        answer.restoreFromModeration(NOW.plusSeconds(1));
        assertThat(answer.isModerationHidden()).isFalse();
        assertThat(answer.isDeleted()).isFalse();
    }
}
