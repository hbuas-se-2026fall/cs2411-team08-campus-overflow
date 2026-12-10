package com.campusoverflow.discovery.domain.duplicate;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import java.time.Instant;
import java.util.List;

/**
 * 重复问题候选：(课程, 源问题, 目标问题) 唯一，源 ID 恒小于目标 ID，保证同一对问题只有一条记录。
 *
 * <p>状态机有两个终态迁移 PENDING → DISMISSED / PENDING → MERGED；重复扫描只刷新相似度与证据，
 * 不把已处置的候选唤回，否则教师每次处置都会被下一次扫描推翻。
 */
public class DuplicateCandidate {

    private final Long id;
    private final long courseId;
    private final long sourceQuestionId;
    private final long targetQuestionId;
    private final double similarity;
    private final List<String> sharedTags;
    private final DuplicateStatus status;
    private final Instant detectedAt;
    private final Long handledBy;
    private final Instant handledAt;

    private DuplicateCandidate(Long id, long courseId, long sourceQuestionId, long targetQuestionId,
                               double similarity, List<String> sharedTags, DuplicateStatus status,
                               Instant detectedAt, Long handledBy, Instant handledAt) {
        if (sourceQuestionId >= targetQuestionId) {
            throw new BusinessRuleException("DIS-1011", "候选问题对必须以 ID 较小者为源问题");
        }
        if (similarity <= 0 || similarity > 1) {
            throw new BusinessRuleException("DIS-1010", "相似度需在 0–1 之间");
        }
        this.id = id;
        this.courseId = courseId;
        this.sourceQuestionId = sourceQuestionId;
        this.targetQuestionId = targetQuestionId;
        this.similarity = similarity;
        this.sharedTags = List.copyOf(sharedTags);
        this.status = status;
        this.detectedAt = detectedAt;
        this.handledBy = handledBy;
        this.handledAt = handledAt;
    }

    public static DuplicateCandidate detect(long courseId, long sourceQuestionId, long targetQuestionId,
                                            double similarity, List<String> sharedTags, Instant now) {
        return new DuplicateCandidate(null, courseId, sourceQuestionId, targetQuestionId, similarity,
                sharedTags, DuplicateStatus.PENDING, now, null, null);
    }

    public static DuplicateCandidate reconstitute(Long id, long courseId, long sourceQuestionId,
                                                  long targetQuestionId, double similarity,
                                                  List<String> sharedTags, DuplicateStatus status,
                                                  Instant detectedAt, Long handledBy, Instant handledAt) {
        return new DuplicateCandidate(id, courseId, sourceQuestionId, targetQuestionId, similarity,
                sharedTags, status, detectedAt, handledBy, handledAt);
    }

    public DuplicateCandidate assignId(long newId) {
        return new DuplicateCandidate(newId, courseId, sourceQuestionId, targetQuestionId, similarity,
                sharedTags, status, detectedAt, handledBy, handledAt);
    }

    /** 重新扫描时刷新相似度与证据，保留处置状态与首次发现时间。 */
    public DuplicateCandidate refresh(double newSimilarity, List<String> newSharedTags) {
        return new DuplicateCandidate(id, courseId, sourceQuestionId, targetQuestionId, newSimilarity,
                newSharedTags, status, detectedAt, handledBy, handledAt);
    }

    /** 忽略候选；已忽略时保持首次处置人与时间为准（幂等）。已合并的候选不能再被忽略。 */
    public DuplicateCandidate dismiss(long operatorId, Instant now) {
        if (status == DuplicateStatus.DISMISSED) {
            return this;
        }
        if (status == DuplicateStatus.MERGED) {
            throw new ConflictException("DIS-1012", "该候选已完成合并，不能再忽略");
        }
        return new DuplicateCandidate(id, courseId, sourceQuestionId, targetQuestionId, similarity,
                sharedTags, DuplicateStatus.DISMISSED, detectedAt, operatorId, now);
    }

    /**
     * 标记候选已合并；已合并时保持首次处置人与时间（幂等），已忽略时拒绝。
     *
     * <p>只有 PENDING 才能走到合并：忽略是教师的明确判断，事后仍可人工合并问题，
     * 但那是另一条入口，不能借候选状态「翻案」。
     */
    public DuplicateCandidate markMerged(long operatorId, Instant now) {
        if (status == DuplicateStatus.MERGED) {
            return this;
        }
        if (status == DuplicateStatus.DISMISSED) {
            throw new ConflictException("DIS-1012", "该候选已被忽略，不能合并");
        }
        return new DuplicateCandidate(id, courseId, sourceQuestionId, targetQuestionId, similarity,
                sharedTags, DuplicateStatus.MERGED, detectedAt, operatorId, now);
    }

    public boolean pending() {
        return status == DuplicateStatus.PENDING;
    }

    public boolean merged() {
        return status == DuplicateStatus.MERGED;
    }

    public boolean belongsTo(long expectedCourseId) {
        return courseId == expectedCourseId;
    }

    public Long id() { return id; }
    public long courseId() { return courseId; }
    public long sourceQuestionId() { return sourceQuestionId; }
    public long targetQuestionId() { return targetQuestionId; }
    public double similarity() { return similarity; }
    public List<String> sharedTags() { return sharedTags; }
    public DuplicateStatus status() { return status; }
    public Instant detectedAt() { return detectedAt; }
    public Long handledBy() { return handledBy; }
    public Instant handledAt() { return handledAt; }
}
