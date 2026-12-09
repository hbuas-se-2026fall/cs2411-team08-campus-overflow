package com.campusoverflow.qa.infrastructure.merge;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 合并留痕（qa_question_merge）：一行对应一次成功的合并，source 上带唯一键。 */
@Entity
@Table(name = "qa_question_merge")
public class QuestionMergeJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_question_id", nullable = false)
    private long sourceQuestionId;

    @Column(name = "target_question_id", nullable = false)
    private long targetQuestionId;

    @Column(name = "candidate_id")
    private Long candidateId;

    @Column(name = "moved_answers", nullable = false)
    private int movedAnswers;

    @Column(name = "moved_comments", nullable = false)
    private int movedComments;

    @Column(name = "moved_votes", nullable = false)
    private int movedVotes;

    @Column(name = "dropped_votes", nullable = false)
    private int droppedVotes;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(name = "merged_by", nullable = false)
    private long mergedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected QuestionMergeJpaEntity() {
    }

    public QuestionMergeJpaEntity(long sourceQuestionId, long targetQuestionId, Long candidateId, int movedAnswers,
                                  int movedComments, int movedVotes, int droppedVotes, String reason,
                                  long mergedBy, Instant createdAt) {
        this.sourceQuestionId = sourceQuestionId;
        this.targetQuestionId = targetQuestionId;
        this.candidateId = candidateId;
        this.movedAnswers = movedAnswers;
        this.movedComments = movedComments;
        this.movedVotes = movedVotes;
        this.droppedVotes = droppedVotes;
        this.reason = reason;
        this.mergedBy = mergedBy;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public long getSourceQuestionId() { return sourceQuestionId; }
    public long getTargetQuestionId() { return targetQuestionId; }
    public Long getCandidateId() { return candidateId; }
    public int getMovedAnswers() { return movedAnswers; }
    public int getMovedComments() { return movedComments; }
    public int getMovedVotes() { return movedVotes; }
    public int getDroppedVotes() { return droppedVotes; }
    public String getReason() { return reason; }
    public long getMergedBy() { return mergedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
