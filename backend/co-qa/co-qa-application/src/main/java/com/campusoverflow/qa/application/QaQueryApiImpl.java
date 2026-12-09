package com.campusoverflow.qa.application;

import com.campusoverflow.qa.api.AnswerRef;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.qa.application.port.QaReadModel;
import com.campusoverflow.qa.application.query.AnswerRow;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.QuestionRepository;
import com.campusoverflow.shared.page.PageRequest;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class QaQueryApiImpl implements QaQueryApi {

    private final QuestionRepository questions;
    private final QaReadModel readModel;

    public QaQueryApiImpl(QuestionRepository questions, QaReadModel readModel) {
        this.questions = questions;
        this.readModel = readModel;
    }

    @Override
    public Optional<QuestionRef> findQuestion(long questionId) {
        // 走领域仓储而非读模型：QuestionRef 带 deleted 标记与 version，需要感知已删除问题与乐观锁版本
        return questions.findById(questionId)
                .map(this::toRef);
    }

    @Override
    public List<AnswerRef> findEndorsedAnswers(long questionId) {
        // 走读模型：已排除软删除；取足量后过滤教师认证（endorsedBy 非空）
        return readModel.findAnswers(questionId, new PageRequest(1, 200)).items().stream()
                .filter(row -> row.endorsedBy() != null)
                .map(row -> toAnswerRef(questionId, row))
                .toList();
    }

    private QuestionRef toRef(Question q) {
        return new QuestionRef(q.id(), q.authorId(), q.courseId(), q.title().value(), q.acceptedAnswerId(),
                q.isDeleted(), q.version());
    }

    private static AnswerRef toAnswerRef(long questionId, AnswerRow row) {
        return new AnswerRef(row.id(), questionId, row.body(), row.score(), row.endorsedBy(), false);
    }
}
