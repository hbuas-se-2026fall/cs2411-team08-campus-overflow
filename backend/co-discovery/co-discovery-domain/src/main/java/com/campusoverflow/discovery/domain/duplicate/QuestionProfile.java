package com.campusoverflow.discovery.domain.duplicate;

import java.time.Instant;
import java.util.List;

/**
 * 判定重复候选所需的问题快照（来自搜索投影，不含正文，避免把大字段搬进内存）。
 */
public record QuestionProfile(long questionId, String title, List<String> tags, int answerCount,
                              boolean accepted, Instant lastActivityAt) {

    public QuestionProfile {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }
}
