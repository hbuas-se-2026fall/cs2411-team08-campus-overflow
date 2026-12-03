package com.campusoverflow.ai.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ChunkJpaRepository extends JpaRepository<ChunkJpaEntity, Long> {

    List<ChunkJpaEntity> findByMaterialId(long materialId);

    /**
     * 批量删除（B09 联调修复）：派生 delete 会先加载再逐条删，且 Hibernate flush 时
     * insert 先于 delete，重复入库会撞 uk_ai_chunk_material_index；JPQL 批量删除立即执行。
     */
    @Modifying
    @Query("delete from ChunkJpaEntity c where c.materialId = :materialId")
    void deleteByMaterialId(@Param("materialId") long materialId);
}
