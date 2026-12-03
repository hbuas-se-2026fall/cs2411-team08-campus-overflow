package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/**
 * AI 生成的答案草稿。Java 终审通过后落库，状态 PENDING——不写 qa_answer、学生不可见、不发奖励（B09 硬规则）。
 * B10 审核队列消费后才能成为正式回答。
 */
public class AnswerDraft {

    private final long id;
    private final long runId;
    private final long questionId;
    private final String content;
    private final String citationsJson;
    private final String evidenceVersion;
    private DraftStatus status;
    private final Instant createdAt;

    private AnswerDraft(long id, long runId, long questionId, String content, String citationsJson,
                        String evidenceVersion, DraftStatus status, Instant createdAt) {
        this.id = id;
        this.runId = runId;
        this.questionId = questionId;
        this.content = content;
        this.citationsJson = citationsJson;
        this.evidenceVersion = evidenceVersion;
        this.status = status;
        this.createdAt = createdAt;
    }

    /** 终审通过，新建待审核草稿。 */
    public static AnswerDraft pending(long id, long runId, long questionId, String content,
                                      String citationsJson, String evidenceVersion, Instant now) {
        return new AnswerDraft(
                id, runId, questionId,
                Guard.requireText(content, 1, 30000, "AI-4003", "草稿正文"),
                Guard.requireText(citationsJson, 2, 8000, "AI-4003", "引用 JSON"),
                Guard.requireText(evidenceVersion, 1, 100, "AI-4003", "证据版本"),
                DraftStatus.PENDING,
                Guard.requireNonNull(now, "AI-4003", "创建时间"));
    }

    public static AnswerDraft reconstitute(long id, long runId, long questionId, String content,
                                           String citationsJson, String evidenceVersion, DraftStatus status,
                                           Instant createdAt) {
        return new AnswerDraft(id, runId, questionId, content, citationsJson, evidenceVersion, status, createdAt);
    }

    /** B10 审核通过（本批不触发，预留行为）。 */
    public void approve() {
        requirePending();
        this.status = DraftStatus.APPROVED;
    }

    /** B10 审核拒绝（本批不触发，预留行为）。 */
    public void reject() {
        requirePending();
        this.status = DraftStatus.REJECTED;
    }

    private void requirePending() {
        if (status != DraftStatus.PENDING) {
            throw new BusinessRuleException("AI-4004", "仅待审核草稿可推进：" + status);
        }
    }

    public long id() { return id; }
    public long runId() { return runId; }
    public long questionId() { return questionId; }
    public String content() { return content; }
    public String citationsJson() { return citationsJson; }
    public String evidenceVersion() { return evidenceVersion; }
    public DraftStatus status() { return status; }
    public Instant createdAt() { return createdAt; }
}
