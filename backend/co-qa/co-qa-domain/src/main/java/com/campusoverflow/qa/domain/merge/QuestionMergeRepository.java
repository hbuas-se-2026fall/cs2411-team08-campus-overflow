package com.campusoverflow.qa.domain.merge;

import java.util.Optional;

/** 合并留痕的持久化端口。 */
public interface QuestionMergeRepository {

    Optional<QuestionMergeRecord> findBySourceQuestion(long sourceQuestionId);

    void save(QuestionMergeRecord record);
}
