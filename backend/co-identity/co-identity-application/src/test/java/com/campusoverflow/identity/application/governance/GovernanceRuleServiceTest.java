package com.campusoverflow.identity.application.governance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B12-2 治理规则版本：分组、当前生效版本的选取（含未来生效）、权限。 */
class GovernanceRuleServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor STUDENT = new Actor(5L, "学生", Role.STUDENT);

    @Test
    void 按规则分组并按生效时间新到旧排列() {
        Fixture f = new Fixture(
                entry(3L, "report_dedup", "举报去重合并", "1.0.0", "2026-09-01T00:00:00Z"),
                entry(4L, "report_dedup", "举报去重合并", "2.0.0", "2027-01-01T00:00:00Z"),
                entry(1L, "knowledge_gap", "课程困惑点分级", "1.0.0", "2026-12-09T00:00:00Z"));

        List<RuleVersionGroup> groups = f.service.rules(ADMIN);

        assertThat(groups).extracting(RuleVersionGroup::ruleKey)
                .containsExactly("report_dedup", "knowledge_gap");
        RuleVersionGroup dedup = groups.get(0);
        assertThat(dedup.history()).extracting(RuleVersionView::version).containsExactly("2.0.0", "1.0.0");
        assertThat(dedup.current()).isNotNull();
        assertThat(dedup.current().version()).isEqualTo("1.0.0");
    }

    @Test
    void 尚无生效版本时当前版本为空但历史仍在() {
        Fixture f = new Fixture(entry(9L, "future_rule", "未来规则", "1.0.0", "2027-06-01T00:00:00Z"));

        List<RuleVersionGroup> groups = f.service.rules(ADMIN);

        assertThat(groups).hasSize(1);
        assertThat(groups.get(0).current()).isNull();
        assertThat(groups.get(0).history()).hasSize(1);
    }

    @Test
    void 恰好生效的版本算当前版本() {
        Fixture f = new Fixture(entry(2L, "knowledge_gap", "课程困惑点分级", "1.0.0", "2026-12-09T08:00:00Z"));

        assertThat(f.service.rules(ADMIN).get(0).current()).isNotNull();
    }

    @Test
    void 非管理员不能查看规则版本() {
        Fixture f = new Fixture(entry(1L, "knowledge_gap", "课程困惑点分级", "1.0.0", "2026-12-01T00:00:00Z"));

        assertThatThrownBy(() -> f.service.rules(STUDENT))
                .isInstanceOf(ForbiddenException.class)
                .extracting(e -> ((ForbiddenException) e).code())
                .isEqualTo("ID-3001");
    }

    private static RuleVersionEntry entry(long id, String ruleKey, String ruleName, String version, String effectiveFrom) {
        return new RuleVersionEntry(id, ruleKey, ruleName, version, "说明", "{}",
                Instant.parse(effectiveFrom), Instant.parse("2026-09-01T00:00:00Z"));
    }

    private static final class Fixture {

        private final GovernanceRuleService service;

        Fixture(RuleVersionEntry... entries) {
            // 端口是单方法接口，直接用 lambda 当假件
            this.service = new GovernanceRuleService(() -> List.of(entries), CLOCK);
        }
    }
}
