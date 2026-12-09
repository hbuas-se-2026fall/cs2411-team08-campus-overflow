package com.campusoverflow.ai.api.event;

import com.campusoverflow.shared.event.IntegrationEvent;
import java.time.Instant;

/**
 * B10-3：教师审核举报/来源失效后，请求对内容做隐藏或恢复。
 * <p>co-ai 只发事件、不改 qa 内容；由 qa 负责人订阅并落地真实的隐藏/恢复。
 * 事件 ID 由审核任务 ID + 动作派生，订阅方据此幂等。</p>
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
