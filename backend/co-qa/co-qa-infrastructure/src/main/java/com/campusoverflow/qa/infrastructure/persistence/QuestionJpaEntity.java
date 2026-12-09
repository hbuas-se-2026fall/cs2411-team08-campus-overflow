package com.campusoverflow.qa.infrastructure.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "qa_question")
public class QuestionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "author_id", nullable = false)
    private long authorId;

    @Column(name = "course_id")
    private Long courseId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, columnDefinition = "MEDIUMTEXT")
    private String body;

    @ElementCollection
    @CollectionTable(name = "qa_question_tag", joinColumns = @JoinColumn(name = "question_id"))
    @Column(name = "tag", length = 30, nullable = false)
    private Set<String> tags = new LinkedHashSet<>();

    @Column(name = "accepted_answer_id")
    private Long acceptedAnswerId;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private int score;

    @Column(name = "answer_count", nullable = false)
    private int answerCount;

    @Column(name = "view_count", nullable = false)
    private int viewCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "moderation_hidden", nullable = false)
    private boolean moderationHidden;

    @Column(name = "moderation_hidden_at")
    private Instant moderationHiddenAt;

    @Column(name = "moderation_hidden_by")
    private Long moderationHiddenBy;

    @Column(name = "moderation_reason", length = 64)
    private String moderationReason;

    @Column(name = "merged_into")
    private Long mergedInto;

    @Version
    private long version;

    protected QuestionJpaEntity() {
    }

    public QuestionJpaEntity(long authorId, Long courseId, Instant createdAt) {
        this.authorId = authorId;
        this.courseId = courseId;
        this.createdAt = createdAt;
        this.status = "OPEN";
    }

    public Long getId() { return id; }
    public long getAuthorId() { return authorId; }
    public Long getCourseId() { return courseId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public Set<String> getTags() { return tags; }
    public Long getAcceptedAnswerId() { return acceptedAnswerId; }
    public void setAcceptedAnswerId(Long acceptedAnswerId) { this.acceptedAnswerId = acceptedAnswerId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getScore() { return score; }
    public int getAnswerCount() { return answerCount; }
    public int getViewCount() { return viewCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    public boolean isModerationHidden() { return moderationHidden; }
    public void setModerationHidden(boolean moderationHidden) { this.moderationHidden = moderationHidden; }
    public Instant getModerationHiddenAt() { return moderationHiddenAt; }
    public void setModerationHiddenAt(Instant moderationHiddenAt) { this.moderationHiddenAt = moderationHiddenAt; }
    public Long getModerationHiddenBy() { return moderationHiddenBy; }
    public void setModerationHiddenBy(Long moderationHiddenBy) { this.moderationHiddenBy = moderationHiddenBy; }
    public String getModerationReason() { return moderationReason; }
    public void setModerationReason(String moderationReason) { this.moderationReason = moderationReason; }
    public Long getMergedInto() { return mergedInto; }
    public void setMergedInto(Long mergedInto) { this.mergedInto = mergedInto; }
    public long getVersion() { return version; }
}
