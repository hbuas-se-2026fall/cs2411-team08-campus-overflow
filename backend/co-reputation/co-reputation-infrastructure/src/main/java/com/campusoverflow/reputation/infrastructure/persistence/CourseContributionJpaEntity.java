package com.campusoverflow.reputation.infrastructure.persistence;

import com.campusoverflow.reputation.domain.CourseContribution;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 只追加：课程贡献流水（B07）。应用代码中不存在对本表的 UPDATE/DELETE。 */
@Entity
@Table(name = "rep_course_contribution")
public class CourseContributionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private long userId;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "event_id", nullable = false, length = 64)
    private String eventId;

    @Column(nullable = false, length = 32)
    private String reason;

    @Column(nullable = false)
    private int delta;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CourseContributionJpaEntity() {
    }

    public CourseContributionJpaEntity(long userId, long courseId, String eventId, String reason, int delta,
                                       Instant createdAt) {
        this.userId = userId;
        this.courseId = courseId;
        this.eventId = eventId;
        this.reason = reason;
        this.delta = delta;
        this.createdAt = createdAt;
    }

    public static CourseContributionJpaEntity from(CourseContribution c) {
        return new CourseContributionJpaEntity(c.userId(), c.courseId(), c.eventId(), c.reason().name(), c.delta(),
                c.createdAt());
    }
}
