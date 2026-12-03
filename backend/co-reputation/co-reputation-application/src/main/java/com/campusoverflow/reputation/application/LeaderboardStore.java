package com.campusoverflow.reputation.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 排行榜存储端口（实现：Redis ZSET，ADR 讨论见 8.x 缓存章节）。 */
public interface LeaderboardStore {

    record Entry(long userId, long score) {
    }

    void increment(long userId, int delta, Instant at);

    List<Entry> top(LeaderboardPeriod period, Instant at, int limit);

    /**
     * 榜单重建（B07）：用流水重放的结果整体替换一个周期榜单。
     * keySuffix 为 AcademicTerm 产出的周期键（如 2026-W49）；实现负责拼完整 key、DEL 后全量写入并恢复 TTL。
     */
    void replace(LeaderboardPeriod period, String keySuffix, Map<Long, Long> scores);
}
