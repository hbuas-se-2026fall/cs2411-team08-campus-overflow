package com.campusoverflow.discovery.domain.gap;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.Locale;

/** 跟进状态：撤销跟进表现为删除记录，因此不存在 OPEN 状态。 */
public enum FollowupStatus {
    HANDLED,
    IGNORED;

    public static FollowupStatus of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("DIS-1004", "跟进状态不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("DIS-1004", "跟进状态只能是 HANDLED 或 IGNORED");
        }
    }
}
