package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.DraftStatus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Repository;

/** AnswerDraftRepository 的 JPA 实现。 */
@Repository
public class AnswerDraftRepositoryAdapter implements AnswerDraftRepository {

    private final AnswerDraftJpaRepository jpa;

    public AnswerDraftRepositoryAdapter(AnswerDraftJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public AnswerDraft save(AnswerDraft draft) {
        AnswerDraftJpaEntity saved = jpa.saveAndFlush(AnswerDraftJpaEntity.from(draft));
        return AnswerDraft.reconstitute(saved.getId(), saved.getRunId(), saved.getQuestionId(), saved.getContent(),
                saved.getCitationsJson(), saved.getEvidenceVersion(), DraftStatus.valueOf(saved.getStatus()),
                saved.getCreatedAt());
    }

    @Override
    public Optional<AnswerDraft> findById(long id) {
        return jpa.findById(id).map(AnswerDraftJpaEntity::toDomain);
    }

    @Override
    public Optional<AnswerDraft> findByRunId(long runId) {
        return jpa.findByRunId(runId).map(AnswerDraftJpaEntity::toDomain);
    }

    @Override
    public List<AnswerDraft> findApprovedCitingChunks(Collection<Long> chunkIds) {
        Set<Long> wanted = new HashSet<>(chunkIds);
        List<AnswerDraft> result = new ArrayList<>();
        for (AnswerDraftJpaEntity entity : jpa.findByStatus(DraftStatus.APPROVED.name())) {
            if (parseCitations(entity.getCitationsJson()).stream().anyMatch(wanted::contains)) {
                result.add(entity.toDomain());
            }
        }
        return result;
    }

    /** 解析 B09 终审写入的 [1,2] 形式引用数组，兼容带空格。 */
    private static List<Long> parseCitations(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        String inner = json.trim();
        if (inner.startsWith("[")) {
            inner = inner.substring(1);
        }
        if (inner.endsWith("]")) {
            inner = inner.substring(0, inner.length() - 1);
        }
        List<Long> ids = new ArrayList<>();
        for (String part : inner.split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // 跳过非法片段，不影响其它引用
            }
        }
        return ids;
    }
}
