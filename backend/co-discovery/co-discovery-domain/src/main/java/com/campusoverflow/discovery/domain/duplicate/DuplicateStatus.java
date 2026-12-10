package com.campusoverflow.discovery.domain.duplicate;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.Locale;

/**
 * 候选处置状态：PENDING → DISMISSED（教师判定不是重复）/ PENDING → MERGED（教师确认并完成合并）。
 *
 * <p>两个终态都不可回退：忽略被重复扫描推翻会让教师每次处置都白做，
 * 合并更不可逆（回答与投票已迁移到目标题）。MERGED 由 B13 引入，表示「已按该候选完成合并」。
 */
public enum DuplicateStatus {
    PENDING,
    DISMISSED,
    MERGED;

    public static DuplicateStatus of(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("DIS-1009", "候选状态不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("DIS-1009", "候选状态只能是 PENDING、DISMISSED 或 MERGED");
        }
    }
}
