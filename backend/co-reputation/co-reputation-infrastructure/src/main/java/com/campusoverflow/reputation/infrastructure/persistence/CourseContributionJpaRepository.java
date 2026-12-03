package com.campusoverflow.reputation.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CourseContributionJpaRepository extends JpaRepository<CourseContributionJpaEntity, Long> {

    /** 课程贡献榜：时间窗 [from, to) 内 delta 求和，按总分降序。 */
    @Query("""
            select c.userId, sum(c.delta) from CourseContributionJpaEntity c
            where c.courseId = :courseId and c.createdAt >= :from and c.createdAt < :to
            group by c.userId
            order by sum(c.delta) desc, c.userId asc
            """)
    List<Object[]> sumByUserBetween(@Param("courseId") long courseId, @Param("from") Instant from,
                                    @Param("to") Instant to, Pageable pageable);

    /** 课程贡献榜（无上界）：时间窗 [from, ∞) 内 delta 求和，按总分降序。 */
    @Query("""
            select c.userId, sum(c.delta) from CourseContributionJpaEntity c
            where c.courseId = :courseId and c.createdAt >= :from
            group by c.userId
            order by sum(c.delta) desc, c.userId asc
            """)
    List<Object[]> sumByUserSince(@Param("courseId") long courseId, @Param("from") Instant from, Pageable pageable);
}
