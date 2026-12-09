package com.campusoverflow.ai.application;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.DraftRevisionRepository;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B10-3：来源失效复核。资料停用/换版后，反查引用了该来源的已发布答案，
 * 为每个答案生成 SOURCE_INVALID 教师复核任务（同课程、同已发布答案不重复建未终结任务）。
 * 反查链：material_id → chunk_ids → 引用这些 chunk 的 APPROVED 草稿 → revision.published_answer_id。
 */
@Service
public class SourceInvalidationService implements SourceInvalidationPort {

    private static final Logger log = Logger.getLogger(SourceInvalidationService.class.getName());

    private final ChunkIdLookup chunkIds;
    private final AnswerDraftRepository drafts;
    private final DraftRevisionRepository revisions;
    private final ReviewTaskRepository tasks;

    public SourceInvalidationService(ChunkIdLookup chunkIds, AnswerDraftRepository drafts,
                                     DraftRevisionRepository revisions, ReviewTaskRepository tasks) {
        this.chunkIds = chunkIds;
        this.drafts = drafts;
        this.revisions = revisions;
        this.tasks = tasks;
    }

    /** 资料实体层提供的 chunk id 查询端口（避免应用层依赖 JPA）。 */
    public interface ChunkIdLookup {
        List<Long> findIdsByMaterialId(long materialId);
    }

    @Override
    @Transactional
    public void onMaterialInvalidated(long materialId, long courseId, Instant now) {
        List<Long> chunkIdList = chunkIds.findIdsByMaterialId(materialId);
        if (chunkIdList.isEmpty()) {
            return;
        }
        Collection<Long> chunkIdSet = new HashSet<>(chunkIdList);
        List<AnswerDraft> impacted = drafts.findApprovedCitingChunks(chunkIdSet);
        if (impacted.isEmpty()) {
            return;
        }
        List<Long> draftIds = impacted.stream().map(AnswerDraft::id).toList();
        Map<Long, Long> draftToAnswer = new LinkedHashMap<>();
        for (DraftRevision revision : revisions.findByDraftIds(draftIds)) {
            if (revision.publishedAnswerId() != null && revision.publishedAnswerId() > 0) {
                draftToAnswer.put(revision.draftId(), revision.publishedAnswerId());
            }
        }
        int created = 0;
        for (AnswerDraft draft : impacted) {
            Long publishedAnswerId = draftToAnswer.get(draft.id());
            if (publishedAnswerId == null) {
                continue;
            }
            // 同一已发布答案已有未终结的 SOURCE_INVALID 任务则不重复建单。
            if (tasks.findOpenBySource("ANSWER", publishedAnswerId, ReviewTaskReason.SOURCE_INVALID).isPresent()) {
                continue;
            }
            // draft_id 保留给 AI_DRAFT 任务（uk_ai_review_draft 唯一）；SOURCE_INVALID 通过来源字段指向已发布答案。
            tasks.save(ReviewTask.open(0, courseId, draft.questionId(), null, draft.runId(),
                    ReviewTaskReason.SOURCE_INVALID, "ANSWER", publishedAnswerId, now));
            created++;
        }
        if (created > 0) {
            log.info("来源失效复核：material=" + materialId + " 生成 SOURCE_INVALID 任务 " + created + " 个");
        }
    }
}
