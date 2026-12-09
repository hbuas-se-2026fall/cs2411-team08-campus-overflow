package com.campusoverflow.ai.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.ai.api.event.ReviewReminderEvent;
import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskQuery;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.shared.event.IntegrationEvent;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReviewReminderScannerTest {

    private static final Instant NOW = Instant.parse("2026-12-09T00:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void timedOutTaskPublishesReminderOncePerBucket() {
        Fixture f = new Fixture();
        f.tasks.db.put(1L, ReviewTask.open(1, 20, 10, null, 5L,
                ReviewTaskReason.INSUFFICIENT_EVIDENCE, NOW.minusSeconds(25 * 3600)));

        int first = f.scanner.scan();
        int second = f.scanner.scan();

        assertThat(first).isEqualTo(1);
        assertThat(second).isZero();
        assertThat(f.publisher.events).hasSize(1);
        ReviewReminderEvent event = (ReviewReminderEvent) f.publisher.events.get(0);
        assertThat(event.taskId()).isEqualTo(1L);
        assertThat(event.courseId()).isEqualTo(20L);
        assertThat(event.reason()).isEqualTo("INSUFFICIENT_EVIDENCE");
        assertThat(f.tasks.actions).hasSize(1);
        assertThat(f.tasks.actions.get(0).action()).isEqualTo(ReviewActionType.REMIND);
    }

    @Test
    void freshTaskIsNotReminded() {
        Fixture f = new Fixture();
        f.tasks.db.put(1L, ReviewTask.open(1, 20, 10, null, 5L,
                ReviewTaskReason.INSUFFICIENT_EVIDENCE, NOW.minusSeconds(3600)));

        assertThat(f.scanner.scan()).isZero();
        assertThat(f.publisher.events).isEmpty();
    }

    @Test
    void eventIdIsDeterministicPerTaskReasonAndBucket() {
        assertThat(ReviewReminderScanner.eventIdFor(1, "REPORT", 10))
                .isEqualTo(ReviewReminderScanner.eventIdFor(1, "REPORT", 10))
                .isNotEqualTo(ReviewReminderScanner.eventIdFor(1, "REPORT", 11))
                .isNotEqualTo(ReviewReminderScanner.eventIdFor(2, "REPORT", 10));
    }

    private static class Fixture {
        final StubTasks tasks = new StubTasks();
        final StubPublisher publisher = new StubPublisher();
        final ReviewReminderScanner scanner = new ReviewReminderScanner(tasks, publisher, CLOCK);
    }

    private static class StubTasks implements ReviewTaskRepository {
        final Map<Long, ReviewTask> db = new LinkedHashMap<>();
        final List<ReviewActionRecord> actions = new ArrayList<>();
        @Override public ReviewTask save(ReviewTask task) { db.put(task.id(), task); return task; }
        @Override public Optional<ReviewTask> findById(long id) { return Optional.ofNullable(db.get(id)); }
        @Override public Optional<ReviewTask> findByDraftId(long draftId) { return Optional.empty(); }
        @Override public Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason) {
            return Optional.empty();
        }
        @Override public Optional<ReviewTask> findOpenBySource(String type, long id, ReviewTaskReason reason) {
            return Optional.empty();
        }
        @Override public PageResult<ReviewTask> findQueue(ReviewTaskQuery q, PageRequest page) {
            return new PageResult<>(List.of(), 0, page.page(), page.size());
        }
        @Override public List<ReviewTask> findTimedOut(Collection<ReviewTaskStatus> statuses, Instant before,
                                                         int offset, int limit) {
            return db.values().stream().filter(t -> statuses.contains(t.status()) && t.createdAt().isBefore(before))
                    .sorted((a, b) -> Long.compare(a.id(), b.id())).skip(offset).limit(limit).toList();
        }
        @Override public boolean existsAction(long taskId, ReviewActionType action, Instant since) {
            return actions.stream().anyMatch(a -> a.taskId() == taskId && a.action() == action
                    && a.createdAt().isAfter(since));
        }
        @Override public void record(ReviewActionRecord action) { actions.add(action); }
        @Override public DraftRevision save(DraftRevision revision) { return revision; }
    }

    private static class StubPublisher implements com.campusoverflow.shared.event.IntegrationEventPublisher {
        final List<IntegrationEvent> events = new ArrayList<>();
        @Override public void publish(IntegrationEvent event) { events.add(event); }
    }
}
