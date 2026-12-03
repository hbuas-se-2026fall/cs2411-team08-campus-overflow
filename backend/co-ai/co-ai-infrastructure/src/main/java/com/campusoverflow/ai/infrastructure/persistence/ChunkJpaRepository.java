package com.campusoverflow.ai.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ChunkJpaRepository extends JpaRepository<ChunkJpaEntity, Long> {

    List<ChunkJpaEntity> findByMaterialId(long materialId);

    void deleteByMaterialId(long materialId);
}
