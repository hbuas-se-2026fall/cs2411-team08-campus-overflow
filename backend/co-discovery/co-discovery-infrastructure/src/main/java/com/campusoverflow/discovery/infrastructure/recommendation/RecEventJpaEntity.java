package com.campusoverflow.discovery.infrastructure.recommendation;

import com.campusoverflow.discovery.domain.recommendation.RecEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "dis_rec_event")
public class RecEventJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_id", nullable = false)
    private long questionId;

    @Column(name = "source_question_id", nullable = false)
    private long sourceQuestionId;

    @Column(nullable = false, length = 16)
    private String kind;

    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RecEventJpaEntity() {
    }

    public RecEventJpaEntity(long questionId, long sourceQuestionId, String kind, Long actorId, Instant createdAt) {
        this.questionId = questionId;
        this.sourceQuestionId = sourceQuestionId;
        this.kind = kind;
        this.actorId = actorId;
        this.createdAt = createdAt;
    }
}
