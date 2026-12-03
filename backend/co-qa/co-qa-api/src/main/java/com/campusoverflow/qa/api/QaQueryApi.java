package com.campusoverflow.qa.api;

import java.util.Optional;

/** Q&A 上下文对外的只读查询接口。 */
public interface QaQueryApi {
    Optional<QuestionRef> findQuestion(long questionId);

    /**
     * 问题下的教师认证答案（endorsedBy 非空），只读，排除软删除。
     * 供 AI 知识库作为可信证据来源（B09 find_endorsed_answers 工具）。
     */
    java.util.List<AnswerRef> findEndorsedAnswers(long questionId);
}
