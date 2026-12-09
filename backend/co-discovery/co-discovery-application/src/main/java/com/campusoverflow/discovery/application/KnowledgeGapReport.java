package com.campusoverflow.discovery.application;

import java.time.Instant;
import java.util.List;

/** 课程困惑点报告：条目 + 共性难点标签 + 统计窗口。 */
public record KnowledgeGapReport(List<KnowledgeGapView> items,
                                 List<GapTagClusterView> tagClusters,
                                 int windowDays,
                                 Instant generatedAt) {

    public KnowledgeGapReport {
        items = List.copyOf(items);
        tagClusters = List.copyOf(tagClusters);
    }
}
