package com.campusoverflow.qa.application;

import com.campusoverflow.qa.api.event.ContentModerationAppliedEvent;
import com.campusoverflow.qa.api.event.ContentModerationRequestedEvent;
import com.campusoverflow.qa.application.port.QuestionListCache;
import com.campusoverflow.qa.domain.Answer;
import com.campusoverflow.qa.domain.AnswerRepository;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.QuestionRepository;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.event.IntegrationEventPublisher;
import com.campusoverflow.shared.event.ProcessedEventStore;
import java.time.Clock;
import java.time.Instant;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 消费治理请求事件，落地 qa 内容可见性并发布治理结果事件。 */
@Component
public class ContentModerationHandler {

    static final String CONSUMER = "qa.content-moderation";

    private final QuestionRepository questions;
    private final AnswerRepository answers;
    private final ProcessedEventStore processed;
    private final IntegrationEventPublisher events;
    private final QuestionListCache listCache;
    private final AuditTrail audit;
    private final Clock clock;

    public ContentModerationHandler(QuestionRepository questions, AnswerRepository answers,
                                    ProcessedEventStore processed, IntegrationEventPublisher events,
                                    QuestionListCache listCache, AuditTrail audit, Clock clock) {
        this.questions = questions;
        this.answers = answers;
        this.processed = processed;
        this.events = events;
        this.listCache = listCache;
        this.audit = audit;
        this.clock = clock;
    }

    @EventListener
    @Transactional
    public void on(ContentModerationRequestedEvent event) {
        if (!processed.markProcessed(event.eventId(), CONSUMER)) {
            return;
        }
        Instant now = clock.instant();
        if ("MODERATE_KEEP".equals(event.action())) {
            audit.record("MODERATION_KEEP", event.operatorId(), event.targetType(),
                    String.valueOf(event.targetId()), "reviewTask=" + event.reviewTaskId());
            return;
        }
        boolean hide = "HIDE".equals(event.action());
        boolean restore = "RESTORE".equals(event.action());
        if (!hide && !restore) {
            throw new IllegalArgumentException("不支持的治理动作: " + event.action());
        }

        if ("QUESTION".equals(event.targetType())) {
            applyToQuestion(event, hide, now);
        } else if ("ANSWER".equals(event.targetType())) {
            applyToAnswer(event, hide, now);
        } else {
            throw new IllegalArgumentException("不支持的治理目标类型: " + event.targetType());
        }
    }

    private void applyToQuestion(ContentModerationRequestedEvent event, boolean hide, Instant now) {
        Question question = questions.findById(event.targetId()).orElse(null);
        if (question == null || question.isDeleted()) {
            return;
        }
        if (hide) {
            if (question.isModerationHidden()) {
                return;
            }
            question.hideForModeration(event.operatorId(), reason(event), now);
        } else {
            if (!question.isModerationHidden()) {
                return;
            }
            question.restoreFromModeration(now);
        }
        questions.save(question);
        publishApplied(event, "QUESTION", question.id(), question.id(), question.authorId(), hide, now);
    }

    private void applyToAnswer(ContentModerationRequestedEvent event, boolean hide, Instant now) {
        Answer answer = answers.findById(event.targetId()).orElse(null);
        if (answer == null || answer.isDeleted()) {
            return;
        }
        if (hide) {
            if (answer.isModerationHidden()) {
                return;
            }
            answer.hideForModeration(event.operatorId(), reason(event), now);
        } else {
            if (!answer.isModerationHidden()) {
                return;
            }
            answer.restoreFromModeration(now);
        }
        answers.save(answer);
        publishApplied(event, "ANSWER", answer.id(), answer.questionId(), answer.authorId(), hide, now);
    }

    private void publishApplied(ContentModerationRequestedEvent event, String targetType, long targetId,
                                long questionId, long authorId, boolean hide, Instant now) {
        // 治理结果事件的 eventId 必须独立于请求事件：请求事件已在 outbox 中占用了 event.eventId()，
        // 若结果事件复用同一 ID 会撞 outbox_event 唯一键（详见 B10-4 端到端修复）。确定性派生保证重复投递仍幂等。
        events.publish(new ContentModerationAppliedEvent(appliedEventId(event.eventId()), now, targetType,
                targetId, questionId, authorId, event.action(), hide, event.reviewTaskId(), event.operatorId()));
        listCache.invalidateAll();
        audit.record(hide ? "CONTENT_HIDDEN" : "CONTENT_RESTORED", event.operatorId(), targetType,
                String.valueOf(targetId), "reviewTask=" + event.reviewTaskId());
    }

    /** 由请求事件 ID 确定性派生结果事件 ID：加后缀以避开 outbox 同 ID 冲突，超长时退化为哈希。 */
    private static String appliedEventId(String sourceEventId) {
        String id = sourceEventId + ":applied";
        return id.length() <= 64 ? id : Integer.toHexString(id.hashCode());
    }

    private static String reason(ContentModerationRequestedEvent event) {
        String reason = "REVIEW:" + event.reviewTaskId();
        return reason.length() <= 64 ? reason : reason.substring(0, 64);
    }
}
