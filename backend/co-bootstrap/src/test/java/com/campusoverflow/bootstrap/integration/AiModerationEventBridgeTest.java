package com.campusoverflow.bootstrap.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.qa.api.event.ContentModerationRequestedEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class AiModerationEventBridgeTest {

    private static class RecordingPublisher implements ApplicationEventPublisher {
        private final List<Object> events = new ArrayList<>();

        @Override
        public void publishEvent(Object event) {
            events.add(event);
        }
    }

    @Test
    void translatesAiEventWithoutChangingEventIdOrTarget() {
        RecordingPublisher publisher = new RecordingPublisher();
        AiModerationEventBridge bridge = new AiModerationEventBridge(publisher);
        Instant occurredAt = Instant.parse("2026-12-09T08:00:00Z");
        var source = new com.campusoverflow.ai.api.event.ContentModerationRequestedEvent(
                "moderation:3:HIDE:4", occurredAt, "ANSWER", 50, "HIDE", 3, 9);

        bridge.on(source);

        assertThat(publisher.events).hasSize(1);
        assertThat(publisher.events.get(0)).isInstanceOf(ContentModerationRequestedEvent.class);
        ContentModerationRequestedEvent translated = (ContentModerationRequestedEvent) publisher.events.get(0);
        assertThat(translated.eventId()).isEqualTo(source.eventId());
        assertThat(translated.occurredAt()).isEqualTo(occurredAt);
        assertThat(translated.targetType()).isEqualTo("ANSWER");
        assertThat(translated.targetId()).isEqualTo(50);
        assertThat(translated.action()).isEqualTo("HIDE");
        assertThat(translated.reviewTaskId()).isEqualTo(3);
        assertThat(translated.operatorId()).isEqualTo(9);
    }
}
