package com.campusoverflow.discovery.infrastructure.duplicate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** 重复问题候选，表内 (course_id, source_question_id, target_question_id) 唯一。 */
@Entity
@Table(name = "dis_duplicate_candidate")
public class DuplicateCandidateJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "source_question_id", nullable = false)
    private long sourceQuestionId;

    @Column(name = "target_question_id", nullable = false)
    private long targetQuestionId;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal similarity;

    @Column(name = "shared_tags", length = 400)
    private String sharedTags;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    @Column(name = "handled_by")
    private Long handledBy;

    @Column(name = "handled_at")
    private Instant handledAt;

    protected DuplicateCandidateJpaEntity() {
    }

    public DuplicateCandidateJpaEntity(long courseId, long sourceQuestionId, long targetQuestionId,
                                       BigDecimal similarity, String sharedTags, String status,
                                       Instant detectedAt) {
        this.courseId = courseId;
        this.sourceQuestionId = sourceQuestionId;
        this.targetQuestionId = targetQuestionId;
        this.similarity = similarity;
        this.sharedTags = sharedTags;
        this.status = status;
        this.detectedAt = detectedAt;
    }

    public Long getId() { return id; }
    public long getCourseId() { return courseId; }
    public long getSourceQuestionId() { return sourceQuestionId; }
    public long getTargetQuestionId() { return targetQuestionId; }
    public BigDecimal getSimilarity() { return similarity; }
    public String getSharedTags() { return sharedTags; }
    public String getStatus() { return status; }
    public Instant getDetectedAt() { return detectedAt; }
    public Long getHandledBy() { return handledBy; }
    public Instant getHandledAt() { return handledAt; }

    public void setSimilarity(BigDecimal similarity) { this.similarity = similarity; }
    public void setSharedTags(String sharedTags) { this.sharedTags = sharedTags; }
    public void setStatus(String status) { this.status = status; }
    public void setHandledBy(Long handledBy) { this.handledBy = handledBy; }
    public void setHandledAt(Instant handledAt) { this.handledAt = handledAt; }
}
