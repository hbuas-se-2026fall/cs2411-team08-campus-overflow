package com.campusoverflow.identity.api.event;

import com.campusoverflow.shared.event.IntegrationEvent;
import java.time.Instant;

/** 课程成员被移除（软删除）。Discovery 据此给被移除者发通知。 */
public record MemberRemovedEvent(String eventId, Instant occurredAt, long courseId, String courseName,
                                 long userId, long removedById) implements IntegrationEvent {
}
