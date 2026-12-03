package com.campusoverflow.reputation.infrastructure.persistence;

import com.campusoverflow.reputation.domain.CourseContribution;
import com.campusoverflow.reputation.domain.CourseContributionRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
public class CourseContributionPersistenceAdapter implements CourseContributionRepository {

    private final CourseContributionJpaRepository jpa;

    public CourseContributionPersistenceAdapter(CourseContributionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public void append(CourseContribution contribution) {
        jpa.save(CourseContributionJpaEntity.from(contribution));
    }

    @Override
    public List<CourseRank> topByCourse(long courseId, Instant from, Instant to, int limit) {
        List<Object[]> rows = to == null
                ? jpa.sumByUserSince(courseId, from, PageRequest.of(0, limit))
                : jpa.sumByUserBetween(courseId, from, to, PageRequest.of(0, limit));
        return rows.stream()
                .map(row -> new CourseRank(((Number) row[0]).longValue(), ((Number) row[1]).longValue()))
                .toList();
    }
}
