package com.campusoverflow.qa.api.event;

import com.campusoverflow.shared.event.IntegrationEvent;
import java.time.Instant;

/**
 * 内容治理已落地：qa 修改可见性后发布，供声誉和搜索投影消费。
 * eventId 沿用治理请求事件 ID，下游以 (eventId, consumer) 去重。
 */
public record ContentModerationAppliedEvent(
        String eventId,
        Instant occurredAt,
        String targetType,
        long targetId,
        long questionId,
        long authorId,
        String action,
        boolean hidden,
        long reviewTaskId,
        long operatorId) implements IntegrationEvent {
}
