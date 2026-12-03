package com.campusoverflow.discovery.infrastructure.recommendation;

import com.campusoverflow.discovery.domain.recommendation.RecEvent;
import com.campusoverflow.discovery.domain.recommendation.RecEventRepository;
import org.springframework.stereotype.Repository;

@Repository
public class RecEventRepositoryAdapter implements RecEventRepository {

    private final RecEventJpaRepository jpa;

    public RecEventRepositoryAdapter(RecEventJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public void append(RecEvent event) {
        jpa.save(new RecEventJpaEntity(event.questionId(), event.sourceQuestionId(), event.kind().name(),
                event.actorId(), event.createdAt()));
    }
}
