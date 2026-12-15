package com.campusoverflow.bootstrap.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.ai.application.AiRunTimeoutScanner;
import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * AI 任务 RUNNING 超时看门狗集成测试（真实 MySQL + Flyway）：
 * 悬挂任务被置为 FAILED，未超时、排队中与其他终态不受影响；重复扫描幂等。
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "co.task.poll-interval-ms=60000",
        "co.ai.run-watchdog-interval-ms=600000",
        "co.ai.run-timeout-ms=600000"
})
class AiRunWatchdogIT {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.39"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    private static final String KEY_PREFIX = "it-watchdog-";

    @Autowired
    AiRunTimeoutScanner scanner;

    @Autowired
    AiRunRepository runs;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM ai_run WHERE idempotency_key LIKE ?", KEY_PREFIX + "%");
    }

    /** 用领域对象落库，保证与生产代码走同一套时间/状态映射。 */
    private void seed(String suffix, String state, Instant createdAt) {
        AiRun run = AiRun.enqueue(0, 9001L, 0L, 9002L, 9003L, KEY_PREFIX + suffix, createdAt);
        switch (state) {
            case "RUNNING" -> run.start();
            case "SUCCEEDED" -> {
                run.start();
                run.succeed();
            }
            case "FAILED" -> {
                run.start();
                run.fail();
            }
            default -> { /* QUEUED 保持初始态 */ }
        }
        runs.save(run);
    }

    private String statusOf(String suffix) {
        return jdbc.queryForObject("SELECT status FROM ai_run WHERE idempotency_key = ?",
                String.class, KEY_PREFIX + suffix);
    }

    @Test
    void 悬挂RUNNING任务被回收且其余状态不受影响() {
        Instant now = Instant.now();
        seed("stale-running", "RUNNING", now.minus(20, ChronoUnit.MINUTES));
        seed("fresh-running", "RUNNING", now.minus(1, ChronoUnit.MINUTES));
        seed("stale-queued", "QUEUED", now.minus(60, ChronoUnit.MINUTES));
        seed("stale-succeeded", "SUCCEEDED", now.minus(60, ChronoUnit.MINUTES));

        int first = scanner.scan();

        assertThat(first).isGreaterThanOrEqualTo(1);
        assertThat(statusOf("stale-running")).isEqualTo("FAILED");
        assertThat(statusOf("fresh-running")).isEqualTo("RUNNING");
        assertThat(statusOf("stale-queued")).isEqualTo("QUEUED");
        assertThat(statusOf("stale-succeeded")).isEqualTo("SUCCEEDED");

        // 幂等：同一批悬挂任务不会被二次改写，其余行保持不变
        assertThat(scanner.scan()).isZero();
        assertThat(statusOf("stale-running")).isEqualTo("FAILED");
    }
}
