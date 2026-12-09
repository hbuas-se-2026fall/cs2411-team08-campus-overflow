package com.campusoverflow.bootstrap.integration;

import com.campusoverflow.qa.api.event.ContentModerationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 把 AI 上下文的治理请求翻译成 qa 上下文的发布语言。
 * <p>只做类型适配，不承载业务判断；保留原 eventId，确保下游幂等语义不变。</p>
 */
@Component
public class AiModerationEventBridge {

    private final ApplicationEventPublisher publisher;

    public AiModerationEventBridge(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @EventListener
    public void on(com.campusoverflow.ai.api.event.ContentModerationRequestedEvent event) {
        publisher.publishEvent(new ContentModerationRequestedEvent(
                event.eventId(),
                event.occurredAt(),
                event.targetType(),
                event.targetId(),
                event.action(),
                event.reviewTaskId(),
                event.operatorId()));
    }
}
