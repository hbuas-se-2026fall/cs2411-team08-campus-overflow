package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.DraftRevision;
import com.campusoverflow.ai.domain.ReviewActionRecord;
import com.campusoverflow.ai.domain.ReviewActionType;
import com.campusoverflow.ai.domain.ReviewTask;
import com.campusoverflow.ai.domain.ReviewTaskQuery;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskRepository;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** 审核任务聚合的 JPA 实现。队列过滤用 Specification，避免 JPQL 可空参数的类型推断问题。 */
@Repository
public class ReviewTaskRepositoryAdapter implements ReviewTaskRepository {

    private final ReviewTaskJpaRepository tasks;
    private final ReviewActionJpaRepository actions;
    private final DraftRevisionJpaRepository revisions;

    public ReviewTaskRepositoryAdapter(ReviewTaskJpaRepository tasks, ReviewActionJpaRepository actions,
                                       DraftRevisionJpaRepository revisions) {
        this.tasks = tasks;
        this.actions = actions;
        this.revisions = revisions;
    }

    @Override
    public ReviewTask save(ReviewTask task) {
        return tasks.saveAndFlush(ReviewTaskJpaEntity.from(task)).toDomain();
    }

    @Override
    public Optional<ReviewTask> findById(long id) {
        return tasks.findById(id).map(ReviewTaskJpaEntity::toDomain);
    }

    @Override
    public Optional<ReviewTask> findByDraftId(long draftId) {
        return tasks.findByDraftId(draftId).map(ReviewTaskJpaEntity::toDomain);
    }

    @Override
    public Optional<ReviewTask> findOpenByRunAndReason(long runId, ReviewTaskReason reason) {
        Specification<ReviewTaskJpaEntity> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("runId"), runId),
                cb.equal(root.get("reason"), reason.name()),
                root.<String>get("status").in(List.of("OPEN", "IN_PROGRESS", "WAITING_INFO")));
        return tasks.findAll(spec, Sort.by(Sort.Order.desc("id"))).stream()
                .findFirst().map(ReviewTaskJpaEntity::toDomain);
    }

    @Override
    public Optional<ReviewTask> findOpenBySource(String sourceType, long sourceId, ReviewTaskReason reason) {
        Specification<ReviewTaskJpaEntity> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("sourceType"), sourceType),
                cb.equal(root.get("sourceId"), sourceId),
                cb.equal(root.get("reason"), reason.name()),
                root.<String>get("status").in(List.of("OPEN", "IN_PROGRESS", "WAITING_INFO")));
        return tasks.findAll(spec, Sort.by(Sort.Order.desc("id"))).stream()
                .findFirst().map(ReviewTaskJpaEntity::toDomain);
    }

    @Override
    public List<ReviewTask> findTimedOut(Collection<ReviewTaskStatus> openStatuses, Instant before,
                                         int offset, int limit) {
        Specification<ReviewTaskJpaEntity> spec = (root, query, cb) -> cb.and(
                root.<String>get("status").in(openStatuses.stream().map(ReviewTaskStatus::name).toList()),
                cb.lessThan(root.<Instant>get("createdAt"), before));
        org.springframework.data.domain.Page<ReviewTaskJpaEntity> page = tasks.findAll(spec,
                org.springframework.data.domain.PageRequest.of(offset, limit, Sort.by(Sort.Order.asc("id"))));
        return page.getContent().stream().map(ReviewTaskJpaEntity::toDomain).toList();
    }

    @Override
    public boolean existsAction(long taskId, ReviewActionType action, Instant since) {
        return actions.existsByTaskIdAndActionAndCreatedAtAfter(taskId, action.name(), since);
    }

    @Override
    public PageResult<ReviewTask> findQueue(ReviewTaskQuery q, PageRequest page) {
        Specification<ReviewTaskJpaEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("courseId"), q.courseId()));
            if (q.status() != null) {
                predicates.add(cb.equal(root.get("status"), q.status().name()));
            }
            if (q.reason() != null) {
                predicates.add(cb.equal(root.get("reason"), q.reason().name()));
            }
            if (q.minPriority() != null) {
                predicates.add(cb.ge(root.<Integer>get("priority"), q.minPriority()));
            }
            if (q.createdBefore() != null) {
                predicates.add(cb.lessThan(root.<Instant>get("createdAt"), q.createdBefore()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<ReviewTaskJpaEntity> result = tasks.findAll(spec,
                org.springframework.data.domain.PageRequest.of(page.page() - 1, page.size(),
                        Sort.by(Sort.Order.desc("priority"), Sort.Order.asc("id"))));
        return new PageResult<>(result.getContent().stream().map(ReviewTaskJpaEntity::toDomain).toList(),
                result.getTotalElements(), page.page(), page.size());
    }

    @Override
    public void record(ReviewActionRecord action) {
        actions.saveAndFlush(ReviewActionJpaEntity.from(action));
    }

    @Override
    public DraftRevision save(DraftRevision revision) {
        return revisions.saveAndFlush(DraftRevisionJpaEntity.from(revision)).toDomain();
    }
}
