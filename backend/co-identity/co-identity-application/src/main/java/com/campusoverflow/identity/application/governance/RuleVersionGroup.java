package com.campusoverflow.identity.application.governance;

import java.util.List;

/**
 * 一条治理规则的分组视图。
 *
 * @param current 当前生效版本；为空表示该规则尚无已生效版本（只登记了未来生效的版本）
 * @param history 全部版本，按生效时间新到旧，含 current 本身
 */
public record RuleVersionGroup(String ruleKey, String ruleName, RuleVersionView current,
                               List<RuleVersionView> history) {
}
