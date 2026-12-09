package com.campusoverflow.ai.application;

import com.campusoverflow.ai.api.event.ReviewReminderEvent;
import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.shared.event.IntegrationEventPublisher;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.logging.Logger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B10-3：审核任务超时提醒扫描。由 infra 层定时任务驱动。
 * 幂等：eventId 由 taskId + reason + 时间桶派生；同一任务同一时间桶只提醒一次，
 * 且 ai_review_action 里有 REMIND 记录时跳过，避免每轮扫描重复通知。
 */
@Service
public class ReviewReminderScanner {

    /** 任务等待超过该小时数即视为超时。 */
    static final int TIMEOUT_HOURS = 24;
    /** 时间桶（小时）：同一桶内对同一任务最多提醒一次。 */
    static final int BUCKET_HOURS = 24;
    private static final int SCAN_LIMIT = 200;

    private static final Logger log = Logger.getLogger(ReviewReminderScanner.class.getName());
    private static final List<ReviewTaskStatus> OPEN_STATUSES = List.of(
            ReviewTaskStatus.OPEN, ReviewTaskStatus.IN_PROGRESS, ReviewTaskStatus.WAITING_INFO);

    private final ReviewTaskRepository tasks;
    private final IntegrationEventPublisher publisher;
    private final Clock clock;

    public ReviewReminderScanner(ReviewTaskRepository tasks, IntegrationEventPublisher publisher, Clock clock) {
        this.tasks = tasks;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Transactional
    public int scan() {
        Instant now = clock.instant();
        Instant before = now.minus(TIMEOUT_HOURS, ChronoUnit.HOURS);
        long bucket = Math.floorDiv(now.getEpochSecond(), BUCKET_HOURS * 3600L);
        Instant since = now.minus(BUCKET_HOURS, ChronoUnit.HOURS);
        int reminded = 0;
        int page = 0;
        // 按 id 稳定分页；写 REMIND action 不改变查询条件，不会导致漏页/重复页。
        while (true) {
            List<ReviewTask> timedOut = tasks.findTimedOut(OPEN_STATUSES, before, page, SCAN_LIMIT);
            if (timedOut.isEmpty()) {
                break;
            }
            for (ReviewTask task : timedOut) {
                String eventId = eventIdFor(task.id(), task.reason().name(), bucket);
                // 事件 ID 自身即幂等键；同时用 action 记录兜底，双保险。
                if (tasks.existsAction(task.id(), ReviewActionType.REMIND, since)) {
                    continue;
                }
                publisher.publish(new ReviewReminderEvent(eventId, now, task.id(), task.courseId(),
                        task.questionId(), task.reason().name(), task.assigneeId()));
                tasks.record(ReviewActionRecord.of(task.id(), task.assigneeId() == null ? 0L : task.assigneeId(),
                        ReviewActionType.REMIND, "等待超时提醒（bucket=" + bucket + "）", task.version(), now));
                reminded++;
            }
            if (timedOut.size() < SCAN_LIMIT) {
                break;
            }
            page++;
        }
        if (reminded > 0) {
            log.info("超时提醒扫描：发出 " + reminded + " 条提醒");
        }
        return reminded;
    }

    /** 供测试/内部复用的确定性 eventId 生成。 */
    static String eventIdFor(long taskId, String reason, long bucket) {
        return "review-remind:" + taskId + ':' + reason + ':' + bucket;
    }
}
