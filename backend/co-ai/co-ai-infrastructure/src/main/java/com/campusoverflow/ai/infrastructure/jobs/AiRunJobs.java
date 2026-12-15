package com.campusoverflow.ai.infrastructure.jobs;

import com.campusoverflow.ai.application.AiRunTimeoutScanner;
import java.util.logging.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * AI 任务悬挂治理定时任务：驱动 {@link AiRunTimeoutScanner} 回收 RUNNING 超时任务。
 * {@code @EnableScheduling} 已在 bootstrap 开启；仿 {@link ReviewTaskJobs}。
 */
@Component
public class AiRunJobs {

    private static final Logger log = Logger.getLogger(AiRunJobs.class.getName());

    private final AiRunTimeoutScanner scanner;

    public AiRunJobs(AiRunTimeoutScanner scanner) {
        this.scanner = scanner;
    }

    @Scheduled(fixedDelayString = "${co.ai.run-watchdog-interval-ms:60000}")
    public void reclaimTimedOutRuns() {
        try {
            scanner.scan();
        } catch (RuntimeException e) {
            // 单轮失败不影响后续轮次；记录后由下一轮重试
            log.warning("AI 任务看门狗扫描失败: " + e.getMessage());
        }
    }
}
