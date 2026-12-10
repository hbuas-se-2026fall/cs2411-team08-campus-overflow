package com.campusoverflow.qa.domain;

import java.util.Optional;

public interface QuestionRepository {
    Optional<Question> findById(long id);

    /**
     * 加行锁读取（SELECT ... FOR UPDATE）：合并这类需要「读-判-写」原子化的用例专用，
     * 防止并发合并同一题、或合并与答题/投票交错。
     */
    Optional<Question> findByIdForUpdate(long id);

    Question save(Question question);

    /** 原子地调整回答数（UPDATE ... SET answer_count = answer_count + ?）。 */
    void adjustAnswerCount(long questionId, int delta);

    /** 原子地调整得分。 */
    void adjustScore(long questionId, int delta);
}
