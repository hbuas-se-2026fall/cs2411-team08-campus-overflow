package com.campusoverflow.discovery.domain.recommendation;

/** 推荐反馈事件仓储（只追加，B07）。 */
public interface RecEventRepository {
    void append(RecEvent event);
}
