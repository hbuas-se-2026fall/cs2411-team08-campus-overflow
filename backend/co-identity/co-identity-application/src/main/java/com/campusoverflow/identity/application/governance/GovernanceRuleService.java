package com.campusoverflow.identity.application.governance;

import com.campusoverflow.identity.application.port.RuleVersionQueryPort;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 用例：管理员查看治理规则版本（只读）。
 *
 * <p>回答的是「某条内容当时为什么被这样处置」——审计日志记录了动作，这里补上动作发生时所依据的规则参数。
 * 版本行的权威来源是随代码发布落库的迁移脚本，服务只负责按规则分组并挑出当前生效版本。
 */
@Service
@Transactional(readOnly = true)
public class GovernanceRuleService {

    /** 同一生效时间的版本按 id 倒序，保证「后写入的更新」这一直觉。 */
    private static final Comparator<RuleVersionEntry> NEWEST_FIRST =
            Comparator.comparing(RuleVersionEntry::effectiveFrom)
                    .thenComparingLong(RuleVersionEntry::id)
                    .reversed();

    private final RuleVersionQueryPort versions;
    private final Clock clock;

    public GovernanceRuleService(RuleVersionQueryPort versions, Clock clock) {
        this.versions = versions;
        this.clock = clock;
    }

    public List<RuleVersionGroup> rules(Actor actor) {
        requireAdmin(actor);
        Instant now = clock.instant();

        Map<String, List<RuleVersionEntry>> byRule = new LinkedHashMap<>();
        for (RuleVersionEntry entry : versions.findAllOrdered()) {
            byRule.computeIfAbsent(entry.ruleKey(), key -> new ArrayList<>()).add(entry);
        }

        List<RuleVersionGroup> groups = new ArrayList<>(byRule.size());
        byRule.forEach((ruleKey, entries) -> {
            List<RuleVersionEntry> ordered = entries.stream().sorted(NEWEST_FIRST).toList();
            RuleVersionView current = ordered.stream()
                    .filter(entry -> !entry.effectiveFrom().isAfter(now))
                    .findFirst()
                    .map(GovernanceRuleService::toView)
                    .orElse(null);
            groups.add(new RuleVersionGroup(ruleKey, ordered.get(0).ruleName(), current,
                    ordered.stream().map(GovernanceRuleService::toView).toList()));
        });
        return groups;
    }

    private static void requireAdmin(Actor actor) {
        if (!actor.isAdmin()) {
            throw new ForbiddenException("ID-3001", "仅管理员可执行该操作");
        }
    }

    private static RuleVersionView toView(RuleVersionEntry entry) {
        return new RuleVersionView(entry.id(), entry.version(), entry.summary(), entry.parameters(),
                entry.effectiveFrom(), entry.createdAt());
    }
}
