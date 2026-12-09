package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.Locale;

/** 举报原因类型。不能按举报次数自动判定内容错误（计划 B10），原因仅作分类与合并键。 */
public enum ReportReasonType {
    SPAM,
    INAPPROPRIATE,
    WRONG,
    OTHER;

    public static ReportReasonType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("AI-4018", "举报原因不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("AI-4018", "非法举报原因：" + raw);
        }
    }
}
