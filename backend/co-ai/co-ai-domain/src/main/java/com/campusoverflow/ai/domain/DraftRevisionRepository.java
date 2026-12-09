package com.campusoverflow.ai.domain;

import java.util.Collection;
import java.util.List;

/** B10-3：草稿修订留痕的只读端口，用于来源失效反查已发布答案。 */
public interface DraftRevisionRepository {

    List<DraftRevision> findByDraftIds(Collection<Long> draftIds);
}
