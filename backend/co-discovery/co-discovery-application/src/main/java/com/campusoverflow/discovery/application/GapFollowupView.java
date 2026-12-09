package com.campusoverflow.discovery.application;

import java.time.Instant;

/** 跟进标记的返回视图。 */
public record GapFollowupView(long questionId, String status, String note, Instant handledAt) {
}
