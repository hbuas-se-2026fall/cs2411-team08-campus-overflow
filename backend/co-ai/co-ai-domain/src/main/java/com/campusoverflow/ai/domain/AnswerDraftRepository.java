package com.campusoverflow.ai.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** AI 草稿持久化端口（B09 只写 PENDING，B10 消费）。 */
public interface AnswerDraftRepository {

    AnswerDraft save(AnswerDraft draft);

    Optional<AnswerDraft> findById(long id);

    Optional<AnswerDraft> findByRunId(long runId);

    /** B10-3 来源失效反查：状态为 APPROVED 且引用了给定 chunk 集合中任一 chunk 的草稿。 */
    List<AnswerDraft> findApprovedCitingChunks(Collection<Long> chunkIds);
}
