package com.campusoverflow.qa.api.event;

import com.campusoverflow.shared.event.IntegrationEvent;
import java.time.Instant;

/** 问题已合并：下游据此删索引、通知源题作者。 */
public record QuestionMergedEvent(String eventId, Instant occurredAt, long sourceQuestionId, long targetQuestionId,
                                  long sourceAuthorId, long targetAuthorId, long mergedBy,
                                  int movedAnswers, int movedComments, int movedVotes, int droppedVotes)
        implements IntegrationEvent {
}
