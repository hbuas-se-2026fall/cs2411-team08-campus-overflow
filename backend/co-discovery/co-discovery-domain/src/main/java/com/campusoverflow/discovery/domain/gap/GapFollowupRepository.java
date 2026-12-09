package com.campusoverflow.discovery.domain.gap;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface GapFollowupRepository {

    Optional<GapFollowup> find(long questionId);

    /** 批量取跟进状态，避免列表页逐条查询。 */
    Map<Long, GapFollowup> findByQuestionIds(Collection<Long> questionIds);

    /** 覆盖写：同一问题只保留一条记录。 */
    void save(GapFollowup followup);

    void delete(long questionId);
}
