package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.application.SourceInvalidationService.ChunkIdLookup;
import java.util.List;
import org.springframework.stereotype.Component;

/** B10-3：资料 → chunk id 列表，供来源失效反查使用。 */
@Component
public class ChunkIdLookupAdapter implements ChunkIdLookup {

    private final ChunkJpaRepository chunks;

    public ChunkIdLookupAdapter(ChunkJpaRepository chunks) {
        this.chunks = chunks;
    }

    @Override
    public List<Long> findIdsByMaterialId(long materialId) {
        return chunks.findByMaterialId(materialId).stream().map(ChunkJpaEntity::getId).toList();
    }
}
