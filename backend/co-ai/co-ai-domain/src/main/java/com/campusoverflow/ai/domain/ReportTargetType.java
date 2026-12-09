package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.Locale;

/** 举报目标类型。B10-3 支持 QUESTION / ANSWER，评论不纳入（YAGNI）。 */
public enum ReportTargetType {
    QUESTION,
    ANSWER;

    public static ReportTargetType parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("AI-4018", "举报目标类型不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("AI-4018", "非法举报目标类型：" + raw);
        }
    }
}
