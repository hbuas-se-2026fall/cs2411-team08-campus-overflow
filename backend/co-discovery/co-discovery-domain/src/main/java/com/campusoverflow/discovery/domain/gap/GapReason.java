package com.campusoverflow.discovery.domain.gap;

/** 困惑点的判定依据，供前端说明「为什么这条被列为困惑点」。 */
public enum GapReason {
    /** 尚无任何回答。 */
    NO_ANSWER,
    /** 无回答且超过 {@code KnowledgeGapPolicy#NO_ANSWER_STALE_DAYS} 天无人处理。 */
    NO_ANSWER_STALE,
    /** 已有回答但尚未采纳，说明仍未达成结论。 */
    UNSOLVED,
    /** 未采纳且超过 {@code KnowledgeGapPolicy#UNSOLVED_STALE_DAYS} 天无新动静。 */
    UNSOLVED_STALE,
    /** 得分为负，说明被投票否定，可能表述不清或存在误导。 */
    NEGATIVE_SCORE,
    /** 同一标签下未解决条目聚集，属共性难点。 */
    TAG_CLUSTER
}
