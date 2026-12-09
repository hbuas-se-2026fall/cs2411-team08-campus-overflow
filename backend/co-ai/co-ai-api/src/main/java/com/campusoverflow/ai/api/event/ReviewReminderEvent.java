package com.campusoverflow.ai.api.event;

import com.campusoverflow.shared.event.IntegrationEvent;
import java.time.Instant;

/**
 * B10-3：审核任务等待超时提醒。定时扫描按 taskId + reason + 时间桶派生 eventId，
 * 订阅方（通知中心）据此幂等去重；每桶最多提醒一次，避免每轮扫描重复通知。
 */
public record ReviewReminderEvent(
        String eventId,
        Instant occurredAt,
        long taskId,
        long courseId,
        long questionId,
        String reason,
        Long assigneeId) implements IntegrationEvent {
}
