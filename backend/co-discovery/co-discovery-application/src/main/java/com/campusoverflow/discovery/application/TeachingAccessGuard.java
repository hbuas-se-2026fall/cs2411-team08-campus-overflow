package com.campusoverflow.discovery.application;

import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import org.springframework.stereotype.Component;

/**
 * 教学反馈类用例的统一权限判定：仅管理员、课程教师或助教可访问。
 *
 * <p>困惑点、周报、重复候选共用同一口径，抽到这里避免三处各写一遍（DRY），
 * 也保证错误码不会因复制粘贴而分叉。
 */
@Component
public class TeachingAccessGuard {

    private final IdentityApi identity;

    public TeachingAccessGuard(IdentityApi identity) {
        this.identity = identity;
    }

    public void requireManager(long courseId, Actor actor) {
        if (actor == null) {
            throw new ForbiddenException("DIS-2003", "需要登录才能查看课程教学反馈");
        }
        if (actor.isAdmin() || identity.canManageCourse(actor.userId(), courseId)) {
            return;
        }
        throw new ForbiddenException("DIS-2002", "无权查看或维护该课程的教学反馈");
    }
}
