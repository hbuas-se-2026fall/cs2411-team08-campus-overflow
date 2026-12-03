package com.campusoverflow.reputation.domain;

import java.time.Instant;
import java.util.List;

public interface CourseContributionRepository {

    void append(CourseContribution contribution);

    /** 课程贡献榜：时间窗 [from, to) 内的 delta 求和（to 为 null 表示不设上界），按总分降序取前 limit。 */
    List<CourseRank> topByCourse(long courseId, Instant from, Instant to, int limit);

    record CourseRank(long userId, long delta) {
    }
}
