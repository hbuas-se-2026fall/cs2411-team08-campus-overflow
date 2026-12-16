package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import com.campusoverflow.ai.domain.AiRunStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * 看门狗单测：按「创建时间超过阈值仍处于 RUNNING」回收，其余状态不得被误伤；多轮扫描幂等。
 */
class AiRunTimeoutScannerTest {

    private static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Duration TIMEOUT = Duration.ofMinutes(10);

    /** 最小内存仓储：仅实现本测试用到的查询/保存。 */
    private static class InMemoryRuns implements AiRunRepository {
        final Map<Long, AiRun> db = new LinkedHashMap<>();

        AiRun seed(long id, AiRunStatus status, Instant createdAt) {
            AiRun run = AiRun.reconstitute(id, 10L, 0L, 20L, 100L, status, "k" + id, createdAt);
            db.put(id, run);
            return run;
        }

        @Override
        public AiRun save(AiRun run) {
            db.put(run.id(), run);
            return run;
        }

        @Override
        public Optional<AiRun> findById(long id) {
            return Optional.ofNullable(db.get(id));
        }

        @Override
        public Optional<AiRun> findByIdempotencyKey(String key) {
            return db.values().stream().filter(r -> r.idempotencyKey().equals(key)).findFirst();
        }

        @Override
        public List<AiRun> findHistory(long questionId, long questionVersion, long requesterId) {
            return List.of();
        }

        @Override
        public long countByQuestionAndRequester(long questionId, long requesterId) {
            return 0;
        }

        @Override
        public List<AiRun> findRunningCreatedBefore(Instant createdBefore, int limit) {
            return db.values().stream()
                    .filter(r -> r.status() == AiRunStatus.RUNNING && r.createdAt().isBefore(createdBefore))
                    .sorted(java.util.Comparator.comparingLong(AiRun::id))
                    .limit(limit)
                    .toList();
        }
    }

    @Test
    void 只回收超时的RUNNING任务且边界时刻不动() {
        InMemoryRuns runs = new InMemoryRuns();
        runs.seed(1, AiRunStatus.RUNNING, NOW.minus(Duration.ofMinutes(11)));   // 超时 → 回收
        runs.seed(2, AiRunStatus.RUNNING, NOW.minus(Duration.ofMinutes(9)));    // 尚未超时 → 保留
        runs.seed(3, AiRunStatus.RUNNING, NOW.minus(TIMEOUT));                  // 恰好在边界 → 保留（严格早于）
        runs.seed(4, AiRunStatus.QUEUED, NOW.minus(Duration.ofMinutes(30)));    // 排队中 → 不动
        runs.seed(5, AiRunStatus.SUCCEEDED, NOW.minus(Duration.ofMinutes(30))); // 终态 → 不动
        runs.seed(6, AiRunStatus.FAILED, NOW.minus(Duration.ofMinutes(30)));    // 终态 → 不动

        AiRunTimeoutScanner scanner = new AiRunTimeoutScanner(runs, CLOCK, TIMEOUT);
        int reclaimed = scanner.scan();

        assertThat(reclaimed).isEqualTo(1);
        assertThat(runs.findById(1)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.FAILED);
        assertThat(runs.findById(2)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.RUNNING);
        assertThat(runs.findById(3)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.RUNNING);
        assertThat(runs.findById(4)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.QUEUED);
        assertThat(runs.findById(5)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.SUCCEEDED);
        assertThat(runs.findById(6)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.FAILED);
    }

    @Test
    void 重复扫描幂等且不会二次改写() {
        InMemoryRuns runs = new InMemoryRuns();
        runs.seed(1, AiRunStatus.RUNNING, NOW.minus(Duration.ofMinutes(11)));
        AiRunTimeoutScanner scanner = new AiRunTimeoutScanner(runs, CLOCK, TIMEOUT);

        assertThat(scanner.scan()).isEqualTo(1);
        assertThat(scanner.scan()).isZero();
        assertThat(runs.findById(1)).get().extracting(AiRun::status).isEqualTo(AiRunStatus.FAILED);
    }
}
