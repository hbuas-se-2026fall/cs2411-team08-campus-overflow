package com.campusoverflow.discovery.domain.search;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 搜索可见范围（B07）：课程私有内容（course_id 非空）只对课程成员可见，
 * 无课程归属内容对所有人可见。unrestricted 表示管理员全量视角。
 * 该对象由应用层根据 Actor 解析后传入搜索端口，SQL 分页前按此过滤。
 */
public record SearchVisibility(Long actorId, Collection<Long> visibleCourseIds, boolean unrestricted) {

    private static final SearchVisibility PUBLIC_ONLY = new SearchVisibility(null, List.of(), false);

    /** 匿名/未登录：只能看到无课程归属的公开内容。 */
    public static SearchVisibility publicOnly() {
        return PUBLIC_ONLY;
    }

    /** 登录用户：公开内容 + 自己加入的课程内容。 */
    public static SearchVisibility of(long actorId, Collection<Long> joinedCourseIds) {
        return new SearchVisibility(actorId, List.copyOf(joinedCourseIds), false);
    }

    /** 管理员：不受课程范围限制。 */
    public static SearchVisibility unrestricted(long actorId) {
        return new SearchVisibility(actorId, List.of(), true);
    }

    /** 该课程 id 是否在可见范围内（null 表示无课程归属，天然公开）。 */
    public boolean allows(Long courseId) {
        if (unrestricted || courseId == null) {
            return true;
        }
        return visibleCourseIds.contains(courseId);
    }
}
