package com.campusoverflow.qa.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import org.junit.jupiter.api.Test;

class AnswerTest {

    private final Actor answerer = new Actor(3, "回答者", Role.STUDENT);
    private final Actor teacher = new Actor(9, "王老师", Role.TEACHER);

    @Test
    void onlyCourseManagerCanEndorseAndOnlyOnce() {
        Question q = QuestionTest.persistedQuestion();
        Answer a = QuestionTest.persistedAnswer(q, answerer.userId(), 50);
        assertThatThrownBy(() -> a.endorse(answerer, false)).isInstanceOf(ForbiddenException.class);
        a.endorse(teacher, true);
        assertThat(a.endorsedBy()).isEqualTo(9L);
        assertThatThrownBy(() -> a.endorse(teacher, true)).isInstanceOf(ConflictException.class);
    }

    @Test
    void acceptedAnswerCannotBeDeletedByItsAuthor() {
        Question q = QuestionTest.persistedQuestion();
        Answer a = QuestionTest.persistedAnswer(q, answerer.userId(), 50);
        assertThatThrownBy(() -> a.softDelete(answerer, false, true, QuestionTest.NOW))
                .isInstanceOf(BusinessRuleException.class);
        a.softDelete(teacher, true, true, QuestionTest.NOW);
        assertThat(a.isDeleted()).isTrue();
    }

    @Test
    void strangersCannotEditOrDelete() {
        Question q = QuestionTest.persistedQuestion();
        Answer a = QuestionTest.persistedAnswer(q, answerer.userId(), 50);
        Actor stranger = new Actor(77, "路人", Role.STUDENT);
        assertThatThrownBy(() -> a.edit(stranger, false, MarkdownBody.ofAnswer("这是被路人篡改后的回答内容"), QuestionTest.NOW))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> a.softDelete(stranger, false, false, QuestionTest.NOW))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void publishAiAssistedUsesReviewerAsAuthorAndMarksSource() {
        Question q = QuestionTest.persistedQuestion();
        Answer a = Answer.publishAiAssisted(q, teacher.userId(),
                MarkdownBody.ofAnswer("教师审核后的 AI 辅助回答正文"), QuestionTest.NOW);

        assertThat(a.authorId()).isEqualTo(teacher.userId());
        assertThat(a.source()).isEqualTo(AnswerSource.AI_ASSISTED);
        assertThat(a.questionId()).isEqualTo(q.id());
        assertThat(a.score()).isZero();
        assertThat(a.endorsedBy()).isNull();
        assertThat(a.isDeleted()).isFalse();
        assertThat(a.createdAt()).isEqualTo(QuestionTest.NOW);
        assertThat(a.updatedAt()).isEqualTo(QuestionTest.NOW);
        assertThat(a.version()).isZero();
        assertThat(a.id()).isNull();
    }

    /** B14-1：教师原样发布草稿时来源是 AI（进「AI 参考」区），作者仍记审核教师。 */
    @Test
    void publishAiKeepsModelContentUnderAiSource() {
        Question q = QuestionTest.persistedQuestion();
        Answer a = Answer.publishAi(q, teacher.userId(),
                MarkdownBody.ofAnswer("模型原文未改的答案正文"), QuestionTest.NOW);

        assertThat(a.source()).isEqualTo(AnswerSource.AI);
        assertThat(a.authorId()).isEqualTo(teacher.userId());
        assertThat(a.questionId()).isEqualTo(q.id());
        assertThat(a.score()).isZero();
        assertThat(a.version()).isZero();
    }

    @Test
    void publishAiAssistedStillRequiresOpenQuestion() {
        Question q = QuestionTest.persistedQuestion();
        q.close(teacher, true);
        assertThatThrownBy(() -> Answer.publishAiAssisted(q, teacher.userId(),
                MarkdownBody.ofAnswer("正文"), QuestionTest.NOW))
                .isInstanceOf(BusinessRuleException.class);
    }
}
