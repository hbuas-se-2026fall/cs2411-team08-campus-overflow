package com.campusoverflow.ai.infrastructure.persistence;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface MaterialJpaRepository extends JpaRepository<MaterialJpaEntity, Long> {

    List<MaterialJpaEntity> findByCourseIdOrderByIdDesc(long courseId, Pageable pageable);

    long countByCourseId(long courseId);

    @Query("select m from MaterialJpaEntity m where m.courseId = :courseId and m.status in :statuses "
            + "and m.validTo is null")
    List<MaterialJpaEntity> findUsable(@Param("courseId") long courseId, @Param("statuses") List<String> statuses);

    @Query("select m from MaterialJpaEntity m where m.courseId = :courseId and m.title = :title "
            + "and m.status <> 'DISABLED' and m.validTo is null")
    List<MaterialJpaEntity> findActiveByTitle(@Param("courseId") long courseId, @Param("title") String title);
}
