package com.campusoverflow.ai.infrastructure.jobs;

import com.campusoverflow.ai.application.ReviewReminderScanner;
import java.util.logging.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** B10-3：审核任务超时提醒定时扫描（仿 ReputationJobs）。@EnableScheduling 已在 bootstrap 开启。 */
@Component
public class ReviewTaskJobs {

    private static final Logger log = Logger.getLogger(ReviewTaskJobs.class.getName());

    private final ReviewReminderScanner scanner;

    public ReviewTaskJobs(ReviewReminderScanner scanner) {
        this.scanner = scanner;
    }

    @Scheduled(fixedDelayString = "${co.ai.review-reminder-interval-ms:600000}")
    public void remindTimedOut() {
        try {
            scanner.scan();
        } catch (RuntimeException e) {
            // 单轮扫描失败不影响后续轮次；记录后由下轮重试
            log.warning("审核任务超时提醒扫描失败: " + e.getMessage());
        }
    }
}
