package com.campusoverflow.ai.domain;

import java.util.Optional;

/** AI 草稿持久化端口（B09 只写 PENDING，B10 消费）。 */
public interface AnswerDraftRepository {

    AnswerDraft save(AnswerDraft draft);

    Optional<AnswerDraft> findById(long id);

    Optional<AnswerDraft> findByRunId(long runId);
}
