package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.domain.recommendation.RecEvent;
import com.campusoverflow.discovery.domain.recommendation.RecEventRepository;
import com.campusoverflow.shared.security.Actor;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用例：相关问题点击上报（B07，供 B09 语义推荐 CTR 评估）。 */
@Service
public class RecTrackingService {

    private final RecEventRepository recEvents;
    private final Clock clock;

    public RecTrackingService(RecEventRepository recEvents, Clock clock) {
        this.recEvents = recEvents;
        this.clock = clock;
    }

    @Transactional
    public void trackClick(Actor actor, long questionId, long sourceQuestionId) {
        recEvents.append(RecEvent.clicked(questionId, sourceQuestionId,
                actor == null ? null : actor.userId(), clock.instant()));
    }
}
