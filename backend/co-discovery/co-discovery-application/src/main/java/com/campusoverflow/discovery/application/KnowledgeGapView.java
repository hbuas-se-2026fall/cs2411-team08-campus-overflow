package com.campusoverflow.discovery.application;

import java.time.Instant;
import java.util.List;

/** 单条困惑点视图：分数与判定依据一并返回，前端可解释「为什么排在前面」。 */
public record KnowledgeGapView(long questionId,
                               String title,
                               int answerCount,
                               int score,
                               boolean accepted,
                               List<String> tags,
                               Instant lastActivityAt,
                               String gapLevel,
                               int gapScore,
                               List<String> reasons,
                               String followupStatus,
                               String followupNote) {

    public KnowledgeGapView {
        tags = List.copyOf(tags);
        reasons = List.copyOf(reasons);
    }
}
