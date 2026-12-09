package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.Report;
import com.campusoverflow.ai.domain.ReportReasonType;
import com.campusoverflow.ai.domain.ReportRepository;
import com.campusoverflow.ai.domain.ReportStatus;
import com.campusoverflow.ai.domain.ReportTargetType;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

/** 举报聚合 JPA 实现。列表过滤用 Specification，去重合并用派生查询。 */
@Repository
public class ReportRepositoryAdapter implements ReportRepository {

    private final ReportJpaRepository reports;

    public ReportRepositoryAdapter(ReportJpaRepository reports) {
        this.reports = reports;
    }

    @Override
    public Report save(Report report) {
        return reports.saveAndFlush(ReportJpaEntity.from(report)).toDomain();
    }

    @Override
    public Optional<Report> findById(long id) {
        return reports.findById(id).map(ReportJpaEntity::toDomain);
    }

    @Override
    public Optional<Report> findByReviewTaskId(long reviewTaskId) {
        return reports.findByReviewTaskId(reviewTaskId).map(ReportJpaEntity::toDomain);
    }

    @Override
    public Optional<Report> findMergeable(ReportTargetType targetType, long targetId,
                                          ReportReasonType reasonType, Instant since) {
        return reports.findByTargetTypeAndTargetIdAndReasonTypeAndStatusAndCreatedAtAfterOrderByIdDesc(
                targetType.name(), targetId, reasonType.name(), ReportStatus.OPEN.name(), since)
                .stream().findFirst().map(ReportJpaEntity::toDomain);
    }

    @Override
    public PageResult<Report> findByCourse(long courseId, ReportStatus status, PageRequest page) {
        Specification<ReportJpaEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("courseId"), courseId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status.name()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Page<ReportJpaEntity> result = reports.findAll(spec,
                org.springframework.data.domain.PageRequest.of(page.page() - 1, page.size(),
                        Sort.by(Sort.Order.desc("id"))));
        return new PageResult<>(result.getContent().stream().map(ReportJpaEntity::toDomain).toList(),
                result.getTotalElements(), page.page(), page.size());
    }
}
