package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.application.ChunkIngestPort;
import com.campusoverflow.ai.application.ChunkMeta;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** ChunkIngestPort 的 JPA 实现：先删旧块再插新块（版本切换），返回自增块 ID。 */
@Repository
public class ChunkIngestAdapter implements ChunkIngestPort {

    private final ChunkJpaRepository jpa;

    public ChunkIngestAdapter(ChunkJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional
    public List<Long> replaceChunks(long materialId, long courseId, List<ChunkMeta> chunks) {
        return replaceChunks(materialId, courseId, 1, null, chunks);
    }

    @Override
    @Transactional
    public List<Long> replaceChunks(long materialId, long courseId, int versionNo,
                                    String sourceHash, List<ChunkMeta> chunks) {
        jpa.deleteByMaterialId(materialId);
        Instant now = Instant.now();
        List<ChunkJpaEntity> saved = jpa.saveAll(chunks.stream()
                .map(c -> new ChunkJpaEntity(materialId, courseId, c.index(), c.content(), c.chapter(),
                        c.pageNo(), c.startOffset(), c.endOffset(), c.tokenCount(), now,
                        versionNo, sourceHash, null))
                .toList());
        return saved.stream().map(ChunkJpaEntity::getId).toList();
    }
}
