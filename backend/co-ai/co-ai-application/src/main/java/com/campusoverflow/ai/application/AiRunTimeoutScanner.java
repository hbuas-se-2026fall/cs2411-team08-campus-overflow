package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.AiRun;
import com.campusoverflow.ai.domain.AiRunRepository;
import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 任务 RUNNING 超时看门狗（悬挂治理）：由 infra 层定时任务驱动。
 *
 * <p>背景：Java 是业务主脑，任务进入 RUNNING 后由 Python 推理子脑回写终态；
 * 若 Python 进程被杀、网络中断或回调丢失，任务会一直停在 RUNNING，前端一直转圈且无法重试。
 * 本扫描按「创建时间超过阈值仍处于 RUNNING」认定为悬挂，沿现有失败路径置为 FAILED，
 * 前端即可按 B14-2 的失败态重新生成。
 *
 * <p>口径与边界：
 * <ul>
 *   <li>以 {@code created_at} 为计时起点（表内无 started_at，单次推理耗时远小于阈值时与 RUNNING 计时等价）；
 *       阈值由 {@code co.ai.run-timeout-ms} 配置，默认 10 分钟；</li>
 *   <li>只回收 RUNNING，不动 QUEUED（排队由 Python 侧认领，属另一条链路）；</li>
 *   <li>幂等：置 FAILED 后不再属于扫描集合；并发下若任务已被回写终态，
 *       {@link AiRun#fail()} 会抛 {@link BusinessRuleException}，此处按「已被处理」跳过，不重试不覆盖。</li>
 * </ul>
 */
@Service
public class AiRunTimeoutScanner {

    /** 单轮最多回收条数，避免长时间持锁。 */
    static final int SCAN_LIMIT = 200;

    private static final Logger log = Logger.getLogger(AiRunTimeoutScanner.class.getName());

    private final AiRunRepository runs;
    private final Clock clock;
    private final Duration timeout;

    @Autowired
    public AiRunTimeoutScanner(AiRunRepository runs, Clock clock,
                               @Value("${co.ai.run-timeout-ms:600000}") long timeoutMs) {
        this(runs, clock, Duration.ofMillis(timeoutMs));
    }

    /** 供测试直接指定阈值。 */
    AiRunTimeoutScanner(AiRunRepository runs, Clock clock, Duration timeout) {
        this.runs = runs;
        this.clock = clock;
        this.timeout = timeout;
    }

    /**
     * 扫描并回收悬挂任务。
     *
     * @return 本轮被置为 FAILED 的任务数
     */
    @Transactional
    public int scan() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(timeout);
        int reclaimed = 0;
        List<Long> ids = new ArrayList<>();
        while (true) {
            List<AiRun> timedOut = runs.findRunningCreatedBefore(cutoff, SCAN_LIMIT);
            if (timedOut.isEmpty()) {
                break;
            }
            int progressed = 0;
            for (AiRun run : timedOut) {
                try {
                    run.fail();
                    runs.save(run);
                    ids.add(run.id());
                    reclaimed++;
                    progressed++;
                } catch (BusinessRuleException e) {
                    // 并发：查询后被 Python 正常回写终态，跳过即可
                }
            }
            // 本批没有推进（全部被并发处理）时退出，避免对同一批反复查询
            if (progressed == 0 || timedOut.size() < SCAN_LIMIT) {
                break;
            }
        }
        if (reclaimed > 0) {
            log.warning("AI 任务看门狗：回收 RUNNING 超时任务 " + reclaimed + " 条，ids=" + ids);
        }
        return reclaimed;
    }
}
