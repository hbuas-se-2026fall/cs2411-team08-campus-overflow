package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.ai.domain.AnswerDraft;
import com.campusoverflow.ai.domain.AnswerDraftRepository;
import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.DraftRevisionRepository;
import com.campusoverflow.ai.domain.DraftStatus;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskQuery;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SourceInvalidationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-09T00:00:00Z");

    @Test
    void invalidatedMaterialCreatesTaskForPublishedAnswerCitingItsChunks() {
        Fixture f = new Fixture();
        f.chunks.ids = List.of(1L, 2L);
        f.drafts.items.add(AnswerDraft.reconstitute(7, 5, 10, "正文", "[1, 2]", "q1",
                DraftStatus.APPROVED, NOW));
        f.revisions.items.add(DraftRevision.reconstitute(1, 7, 9, "原文", "正文", 5001L, NOW));

        f.service.onMaterialInvalidated(99, 20, NOW);

        assertThat(f.tasks.db).hasSize(1);
        ReviewTask task = f.tasks.db.values().iterator().next();
        assertThat(task.reason()).isEqualTo(ReviewTaskReason.SOURCE_INVALID);
        assertThat(task.sourceType()).isEqualTo("ANSWER");
        assertThat(task.sourceId()).isEqualTo(5001L);
        assertThat(task.questionId()).isEqualTo(10);
        assertThat(task.draftId()).isNull();
        assertThat(task.runId()).isEqualTo(5L);
        assertThat(task.status()).isEqualTo(ReviewTaskStatus.OPEN);
    }

    @Test
    void noChunksOrNoPublishedRevisionCreatesNothing() {
        Fixture f = new Fixture();
        f.service.onMaterialInvalidated(99, 20, NOW); // 无 chunk
        assertThat(f.tasks.db).isEmpty();

        f.chunks.ids = List.of(1L);
        f.drafts.items.add(AnswerDraft.reconstitute(7, 5, 10, "正文", "[1]", "q1",
                DraftStatus.APPROVED, NOW));
        f.service.onMaterialInvalidated(99, 20, NOW); // 无 revision
        assertThat(f.tasks.db).isEmpty();
    }

    @Test
    void existingOpenSourceInvalidTaskIsNotDuplicated() {
        Fixture f = new Fixture();
        f.chunks.ids = List.of(1L);
        f.drafts.items.add(AnswerDraft.reconstitute(7, 5, 10, "正文", "[1]", "q1",
                DraftStatus.APPROVED, NOW));
        f.revisions.items.add(DraftRevision.reconstitute(1, 7, 9, "原文", "正文", 5001L, NOW));
        f.tasks.db.put(1L, ReviewTask.open(1, 20, 10, null, null,
                ReviewTaskReason.SOURCE_INVALID, "ANSWER", 5001L, NOW));

        f.service.onMaterialInvalidated(99, 20, NOW);

        assertThat(f.tasks.db).hasSize(1);
    }

    private static class Fixture {
        final StubChunks chunks = new StubChunks();
        final StubDrafts drafts = new StubDrafts();
        final StubRevisions revisions = new StubRevisions();
        final StubTasks tasks = new StubTasks();
        final SourceInvalidationService service = new SourceInvalidationService(chunks, drafts, revisions,
                tasks);
    }

    private static class StubChunks implements SourceInvalidationService.ChunkIdLookup {
        List<Long> ids = List.of();
        @Override public List<Long> findIdsByMaterialId(long materialId) { return ids; }
    }

    private static class StubDrafts implements AnswerDraftRepository {
        final List<AnswerDraft> items = new ArrayList<>();
        @Override public AnswerDraft save(AnswerDraft draft) { items.add(draft); return draft; }
        @Override public Optional<AnswerDraft> findById(long id) { return Optional.empty(); }
        @Override public Optional<AnswerDraft> findByRunId(long runId) { return Optional.empty(); }
        @Override public List<AnswerDraft> findApprovedCitingChunks(Collection<Long> chunkIds) {
            return items.stream().filter(d -> d.status() == DraftStatus.APPROVED).toList();
        }
    }

    private static class StubRevisions implements DraftRevisionRepository {
        final List<DraftRevision> items = new ArrayList<>();
        @Override public List<DraftRevision> findByDraftIds(Collection<Long> draftIds) {
            return items.stream().filter(r -> draftIds.contains(r.draftId())).toList();
        }
    }

    private static class StubTasks implements ReviewTaskRepository {
        final Map<Long, ReviewTask> db = new LinkedHashMap<>();
        long seq = 2;
        @Override public ReviewTask save(ReviewTask task) {
            ReviewTask stored = ReviewTask.reconstitute(task.id() == 0 ? seq++ : task.id(), task.courseId(),
                    task.questionId(), task.draftId(), task.runId(), task.reason(), task.priority(),
                    task.status(), task.assigneeId(), task.version(), task.comment(), task.sourceType(),
                    task.sourceId(), task.createdAt(), task.updatedAt(), task.resolvedAt());
            db.put(stored.id(), stored);
            return stored;
        }
        @Override public Optional<ReviewTask> findById(long id) { return Optional.ofNullable(db.get(id)); }
        @Override public Optional<ReviewTask> findByDraftId(long draftId) { return Optional.empty(); }
        @Override public Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason) {
            return Optional.empty();
        }
        @Override public Optional<ReviewTask> findOpenBySource(String type, long id, ReviewTaskReason reason) {
            return db.values().stream().filter(t -> type.equals(t.sourceType()) && t.sourceId() != null
                    && t.sourceId() == id && t.reason() == reason && t.status().isOpen()).findFirst();
        }
        @Override public PageResult<ReviewTask> findQueue(ReviewTaskQuery q, PageRequest page) {
            return new PageResult<>(List.of(), 0, page.page(), page.size());
        }
        @Override public List<ReviewTask> findTimedOut(Collection<ReviewTaskStatus> statuses, Instant before,
                                                         int offset, int limit) { return List.of(); }
        @Override public boolean existsAction(long taskId, ReviewActionType action, Instant since) {
            return false;
        }
        @Override public void record(ReviewActionRecord action) { }
        @Override public DraftRevision save(DraftRevision revision) { return revision; }
    }
}
