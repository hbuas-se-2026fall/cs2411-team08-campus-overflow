package com.campusoverflow.discovery.application;

import com.campusoverflow.shared.domain.BusinessRuleException;

/**
 * 教学反馈类查询的公共参数边界（窗口天数、返回条数）。
 *
 * <p>困惑点、周报、重复候选三个用例的门槛不同但校验方式相同，收敛到一处，
 * 避免三份 if 逐字复制后错误码与提示语分叉（DRY）。
 */
final class QueryBounds {

    private QueryBounds() {
    }

    static int windowDays(Integer raw, int fallback, int max, String label) {
        if (raw == null) {
            return fallback;
        }
        if (raw < 1 || raw > max) {
            throw new BusinessRuleException("DIS-1003", label + "需在 1–" + max + " 天之间");
        }
        return raw;
    }

    static int limit(Integer raw, int fallback, int max) {
        if (raw == null) {
            return fallback;
        }
        if (raw < 1 || raw > max) {
            throw new BusinessRuleException("DIS-1003", "返回条数需在 1–" + max + " 之间");
        }
        return raw;
    }
}
