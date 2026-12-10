package com.campusoverflow.qa.application;

import com.campusoverflow.qa.api.AiAnswerPublishApi;
import com.campusoverflow.qa.api.AiAnswerPublishCommand;
import com.campusoverflow.qa.api.event.AnswerSubmittedEvent;
import com.campusoverflow.qa.application.port.QuestionListCache;
import com.campusoverflow.qa.domain.Answer;
import com.campusoverflow.qa.domain.AnswerRepository;
import com.campusoverflow.qa.domain.MarkdownBody;
import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.QuestionRepository;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.event.EventIds;
import com.campusoverflow.shared.event.IntegrationEventPublisher;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * B10-2：AI 辅助回答发布用例。
 * 与普通回答提交同构（答案计数 / AnswerSubmittedEvent / 列表缓存失效 / 审计），
 * 复用既有集成事件即可让通知中心、搜索索引与徽章投影按原有规则消费，
 * 且事件与业务数据落在同一事务（Outbox MANDATORY），天然幂等。
 */
@Service
public class AiAnswerPublishApiImpl implements AiAnswerPublishApi {

    private final QuestionRepository questions;
    private final AnswerRepository answers;
    private final IntegrationEventPublisher events;
    private final QuestionListCache listCache;
    private final AuditTrail audit;

    public AiAnswerPublishApiImpl(QuestionRepository questions, AnswerRepository answers,
                                  IntegrationEventPublisher events, QuestionListCache listCache, AuditTrail audit) {
        this.questions = questions;
        this.answers = answers;
        this.events = events;
        this.listCache = listCache;
        this.audit = audit;
    }

    @Override
    @Transactional
    public long publish(AiAnswerPublishCommand cmd) {
        Question question = questions.findById(cmd.questionId())
                .orElseThrow(() -> new NotFoundException("QA-2004", "问题不存在"));
        Instant now = cmd.occurredAt();
        MarkdownBody body = MarkdownBody.ofAnswer(cmd.content());
        // B14-1：来源由 co-ai 判定后随命令下发，这里只做映射——原文未改是「AI 参考」，教师改过是「AI 辅助」
        Answer answer = answers.save(switch (cmd.origin()) {
            case DRAFT_UNCHANGED -> Answer.publishAi(question, cmd.reviewerId(), body, now);
            case REVIEWER_EDITED -> Answer.publishAiAssisted(question, cmd.reviewerId(), body, now);
        });
        questions.adjustAnswerCount(cmd.questionId(), 1);
        events.publish(new AnswerSubmittedEvent(EventIds.next(), now, answer.id(), question.id(),
                cmd.reviewerId(), question.authorId(), question.title().value()));
        listCache.invalidateAll();
        audit.record("AI_ANSWER_PUBLISHED", cmd.reviewerId(), "ANSWER", String.valueOf(answer.id()),
                "aiDraft=" + cmd.aiDraftId() + " source=" + answer.source());
        return answer.id();
    }
}
