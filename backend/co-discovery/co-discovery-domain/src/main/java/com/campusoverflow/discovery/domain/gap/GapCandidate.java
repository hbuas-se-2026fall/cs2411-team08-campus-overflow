package com.campusoverflow.discovery.domain.gap;

import java.time.Instant;
import java.util.List;

/**
 * 困惑点评估所需的只读快照，全部来自 discovery 自己的搜索投影
 * （dis_search_doc + dis_question_tag），不跨上下文取数。
 */
public record GapCandidate(long questionId,
                           Long courseId,
                           String title,
                           int answerCount,
                           int score,
                           boolean accepted,
                           List<String> tags,
                           Instant lastActivityAt) {

    public GapCandidate {
        tags = tags == null ? List.of() : List.copyOf(tags);
    }

    /** 是否仍未达成结论：未采纳即视为未解决（有无回答都算）。 */
    public boolean unresolved() {
        return !accepted;
    }
}
