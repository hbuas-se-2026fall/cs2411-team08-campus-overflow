package com.campusoverflow.identity.interfaces;

import com.campusoverflow.identity.application.governance.GovernanceRuleService;
import com.campusoverflow.identity.application.governance.RuleVersionGroup;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 治理规则版本查询。URL 级授权（hasRole ADMIN）在 SecurityConfig 中配置，应用层再校验一次。 */
@Tag(name = "管理 Admin")
@RestController
@RequestMapping("/api/v1/admin/governance")
public class GovernanceRuleController {

    private final GovernanceRuleService rules;

    public GovernanceRuleController(GovernanceRuleService rules) {
        this.rules = rules;
    }

    @Operation(summary = "治理规则版本（当前生效 + 变更历史）")
    @GetMapping("/rules")
    public List<RuleVersionGroup> rules(@Parameter(hidden = true) Actor actor) {
        return rules.rules(actor);
    }
}
