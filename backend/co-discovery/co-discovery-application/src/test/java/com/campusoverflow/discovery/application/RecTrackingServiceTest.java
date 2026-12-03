package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.discovery.application.fake.DiscoveryFixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.InMemoryRecEvents;
import com.campusoverflow.discovery.domain.recommendation.RecEvent;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import org.junit.jupiter.api.Test;

class RecTrackingServiceTest {

    private final InMemoryRecEvents recEvents = new InMemoryRecEvents();
    private final RecTrackingService service = new RecTrackingService(recEvents, DiscoveryFixtures.fixedClock());

    @Test
    void clickIsRecordedWithActor() {
        Actor actor = new Actor(3, "小明", Role.STUDENT);

        service.trackClick(actor, 10, 42);

        assertThat(recEvents.items).hasSize(1);
        RecEvent event = recEvents.items.get(0);
        assertThat(event.kind()).isEqualTo(RecEvent.Kind.CLICKED);
        assertThat(event.questionId()).isEqualTo(10L);
        assertThat(event.sourceQuestionId()).isEqualTo(42L);
        assertThat(event.actorId()).isEqualTo(3L);
        assertThat(event.createdAt()).isEqualTo(DiscoveryFixtures.NOW);
    }

    @Test
    void anonymousClickRecordsNullActor() {
        service.trackClick(null, 10, 42);

        assertThat(recEvents.items).hasSize(1);
        assertThat(recEvents.items.get(0).actorId()).isNull();
    }
}
