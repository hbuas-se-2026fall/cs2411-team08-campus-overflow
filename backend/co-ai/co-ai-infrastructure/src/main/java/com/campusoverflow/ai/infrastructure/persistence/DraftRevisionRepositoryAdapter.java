package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.DraftRevisionRepository;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Repository;

/** B10-3：草稿修订留痕只读实现，用于来源失效反查已发布答案。 */
@Repository
public class DraftRevisionRepositoryAdapter implements DraftRevisionRepository {

    private final DraftRevisionJpaRepository jpa;

    public DraftRevisionRepositoryAdapter(DraftRevisionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<DraftRevision> findByDraftIds(Collection<Long> draftIds) {
        return jpa.findByDraftIdIn(draftIds).stream().map(DraftRevisionJpaEntity::toDomain).toList();
    }
}
