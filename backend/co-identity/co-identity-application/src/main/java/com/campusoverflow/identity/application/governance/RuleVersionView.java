package com.campusoverflow.identity.application.governance;

import java.time.Instant;

/** 对外的版本视图：只保留管理端展示与追溯所需的字段。 */
public record RuleVersionView(long id, String version, String summary, String parameters,
                              Instant effectiveFrom, Instant createdAt) {
}
