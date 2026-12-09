package com.campusoverflow.discovery.domain.duplicate;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.Locale;

/**
 * 候选处置状态。
 *
 * <p>只定义 PENDING / DISMISSED：真正的「合并」要转移回答、投票与采纳关系，属 qa 聚合的职责，
 * 单独立批处理。这里不预留 MERGED，避免出现永远置不上的状态（YAGNI）。
 */
public enum DuplicateStatus {
    PENDING,
    DISMISSED;

    public static DuplicateStatus of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("DIS-1009", "候选状态不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("DIS-1009", "候选状态只能是 PENDING 或 DISMISSED");
        }
    }
}
