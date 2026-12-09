package com.campusoverflow.qa.api.event;

import com.campusoverflow.shared.event.IntegrationEvent;
import java.time.Instant;

/**
 * 内容治理请求：由 AI 审核任务发起，qa 负责落地真实内容可见性。
 * targetType 取 QUESTION / ANSWER；action 取 HIDE / RESTORE / MODERATE_KEEP。
 */
public record ContentModerationRequestedEvent(
        String eventId,
        Instant occurredAt,
        String targetType,
        long targetId,
        String action,
        long reviewTaskId,
        long operatorId) implements IntegrationEvent {
}
