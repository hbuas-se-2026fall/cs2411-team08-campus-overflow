package com.campusoverflow.identity.application.governance;

import java.time.Instant;

/** 规则版本条目：只读投影，字段与平台表 governance_rule_version 一一对应。 */
public record RuleVersionEntry(long id, String ruleKey, String ruleName, String version, String summary,
                               String parameters, Instant effectiveFrom, Instant createdAt) {
}
