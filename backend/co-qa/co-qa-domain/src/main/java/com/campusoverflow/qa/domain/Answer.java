package com.campusoverflow.qa.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import java.time.Instant;
import java.util.Objects;

/**
 * 回答聚合根。独立于 Question 聚合以降低并发冲突，通过 questionId 引用问题。
 * "是否被采纳"由 Question.acceptedAnswerId 决定（单一事实来源），这里不重复存储。
 * 认证绑定到答案内容版本：正文一旦被编辑，当前认证即失效，由应用层写历史并发布冲正事件。
 */
public class Answer {

    private Long id;
    private final long questionId;
    private final long authorId;
    private MarkdownBody body;
    private final AnswerSource source;
    private final int score;
    private Long endorsedBy;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant deletedAt;
    private boolean moderationHidden;
    private Instant moderationHiddenAt;
    private long moderationHiddenBy;
    private String moderationReason;
    private final long version;

    private Answer(Long id, long questionId, long authorId, MarkdownBody body, AnswerSource source, int score,
                   Long endorsedBy, Instant createdAt, Instant updatedAt, Instant deletedAt, long version) {
        this(id, questionId, authorId, body, source, score, endorsedBy, createdAt, updatedAt, deletedAt,
                false, null, 0, null, version);
    }

    private Answer(Long id, long questionId, long authorId, MarkdownBody body, AnswerSource source, int score,
                   Long endorsedBy, Instant createdAt, Instant updatedAt, Instant deletedAt,
                   boolean moderationHidden, Instant moderationHiddenAt, long moderationHiddenBy,
                   String moderationReason, long version) {
        this.id = id;
        this.questionId = questionId;
        this.authorId = authorId;
        this.body = Objects.requireNonNull(body);
        this.source = Objects.requireNonNull(source);
        this.score = score;
        this.endorsedBy = endorsedBy;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.deletedAt = deletedAt;
        this.moderationHidden = moderationHidden;
        this.moderationHiddenAt = moderationHiddenAt;
        this.moderationHiddenBy = moderationHiddenBy;
        this.moderationReason = moderationReason;
        this.version = version;
    }

    public static Answer submit(Question question, long authorId, MarkdownBody body, Instant now) {
        Objects.requireNonNull(question, "question 不能为空");
        question.ensureOpenForAnswers();
        // updated_at 非空约束：提交即视为最后更新（B09 联调修复，qa_answer.updated_at 为 NOT NULL）
        return new Answer(null, question.id(), authorId, body, AnswerSource.HUMAN, 0, null, now, now, null, 0);
    }

    /**
     * B10-2：教师审核通过的 AI 辅助回答。作者为审核教师（承担内容责任），
     * source=AI_ASSISTED；草稿原文与修订内容由 co-ai 的 ai_draft_revision 单独留痕。
     * 不改动 {@link #submit} 的既有行为，也不在草稿阶段产生任何奖励。
     */
    public static Answer publishAiAssisted(Question question, long reviewerId, MarkdownBody body, Instant now) {
        return publishFromAi(question, reviewerId, body, AnswerSource.AI_ASSISTED, now);
    }

    /**
     * B14-1：教师原样发布 AI 草稿（正文未改）的回答，source=AI。
     * 与 {@link #publishAiAssisted} 的唯一差别是来源标记：本文本真身是模型输出，
     * 前端据此把回答放进「AI 参考」区并禁用人工奖励操作；作者仍记为审核教师（承担内容责任）。
     */
    public static Answer publishAi(Question question, long reviewerId, MarkdownBody body, Instant now) {
        return publishFromAi(question, reviewerId, body, AnswerSource.AI, now);
    }

    /** 来源标记只由上面两个工厂决定，避免调用方随意构造 AI 来源。 */
    private static Answer publishFromAi(Question question, long reviewerId, MarkdownBody body,
                                        AnswerSource source, Instant now) {
        Objects.requireNonNull(question, "question 不能为空");
        question.ensureOpenForAnswers();
        return new Answer(null, question.id(), reviewerId, body, source, 0, null, now, now, null, 0);
    }

    /** 旧调用点兼容：历史数据一律视为人工回答。 */
    public static Answer reconstitute(Long id, long questionId, long authorId, MarkdownBody body, int score,
                                      Long endorsedBy, Instant createdAt, Instant updatedAt, Instant deletedAt,
                                      long version) {
        return reconstitute(id, questionId, authorId, body, AnswerSource.HUMAN, score, endorsedBy, createdAt,
                updatedAt, deletedAt, version);
    }

    public static Answer reconstitute(Long id, long questionId, long authorId, MarkdownBody body, AnswerSource source,
                                      int score, Long endorsedBy, Instant createdAt, Instant updatedAt,
                                      Instant deletedAt, long version) {
        return new Answer(id, questionId, authorId, body, source, score, endorsedBy, createdAt, updatedAt,
                deletedAt, version);
    }

    /** 持久化重建：保留治理隐藏状态。 */
    public static Answer reconstitute(Long id, long questionId, long authorId, MarkdownBody body, AnswerSource source,
                                      int score, Long endorsedBy, Instant createdAt, Instant updatedAt,
                                      Instant deletedAt, boolean moderationHidden, Instant moderationHiddenAt,
                                      long moderationHiddenBy, String moderationReason, long version) {
        return new Answer(id, questionId, authorId, body, source, score, endorsedBy, createdAt, updatedAt,
                deletedAt, moderationHidden, moderationHiddenAt, moderationHiddenBy, moderationReason, version);
    }

    /** 编辑后当前认证失效（由应用层据此写 REVOKE 历史并发冲正事件）。 */
    public void edit(Actor actor, boolean actorManagesCourse, MarkdownBody newBody, Instant now) {
        ensureNotDeleted();
        ensureCanManage(actor, actorManagesCourse);
        this.body = Objects.requireNonNull(newBody);
        this.updatedAt = now;
        this.endorsedBy = null;
    }

    /** 教师认证：课程教师/助教为优质回答打上"教师认证"标记。 */
    public void endorse(Actor actor, boolean actorManagesCourse) {
        ensureNotDeleted();
        if (!actorManagesCourse) {
            throw new ForbiddenException("QA-1022", "只有课程管理者可以认证回答");
        }
        if (this.endorsedBy != null) {
            throw new ConflictException("QA-1023", "该回答已被认证，且认证后不可重复认证");
        }
        this.endorsedBy = actor.userId();
    }

    /** 撤销认证：仅课程管理者；未认证时撤销无意义。 */
    public void revokeEndorsement(Actor actor, boolean actorManagesCourse) {
        ensureNotDeleted();
        if (!actorManagesCourse) {
            throw new ForbiddenException("QA-1022", "只有课程管理者可以撤销认证");
        }
        if (this.endorsedBy == null) {
            throw new ConflictException("QA-1028", "该回答当前没有有效认证");
        }
        this.endorsedBy = null;
    }

    /** 被采纳的回答不能由回答者本人删除（避免"先骗采纳再删除"），课程管理者可删除。 */
    public void softDelete(Actor actor, boolean actorManagesCourse, boolean accepted, Instant now) {
        ensureNotDeleted();
        if (!actorManagesCourse) {
            if (accepted) {
                throw new BusinessRuleException("QA-1013", "已采纳的回答不能由回答者本人删除，请联系课程教师处理");
            }
            ensureCanManage(actor, false);
        }
        this.deletedAt = now;
        this.updatedAt = now;
    }

    private void ensureNotDeleted() {
        if (deletedAt != null) {
            throw new BusinessRuleException("QA-1016", "回答已删除");
        }
    }

    /** 回答者本人或课程管理者之外的操作者一律拒绝（QA-1024）。 */
    private void ensureCanManage(Actor actor, boolean actorManagesCourse) {
        if (!actorManagesCourse && (actor == null || actor.userId() != authorId)) {
            throw new ForbiddenException("QA-1024", "只有回答者本人或课程管理者可以执行该操作");
        }
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** 治理隐藏：只影响可见性，不修改回答删除状态与采纳关系。 */
    public void hideForModeration(long operatorId, String reason, Instant now) {
        ensureNotDeleted();
        this.moderationHidden = true;
        this.moderationHiddenAt = now;
        this.moderationHiddenBy = operatorId;
        this.moderationReason = reason;
        this.updatedAt = now;
    }

    /** 治理恢复：不恢复任何已冲正奖励。 */
    public void restoreFromModeration(Instant now) {
        this.moderationHidden = false;
        this.moderationHiddenAt = null;
        this.moderationHiddenBy = 0;
        this.moderationReason = null;
        this.updatedAt = now;
    }

    public boolean isModerationHidden() {
        return moderationHidden;
    }

    public Instant moderationHiddenAt() { return moderationHiddenAt; }
    public long moderationHiddenBy() { return moderationHiddenBy; }
    public String moderationReason() { return moderationReason; }

    public void assignId(long id) {
        if (this.id != null) {
            throw new IllegalStateException("ID 已分配");
        }
        this.id = id;
    }

    public Long id() { return id; }
    public long questionId() { return questionId; }
    public long authorId() { return authorId; }
    public MarkdownBody body() { return body; }
    public AnswerSource source() { return source; }
    public int score() { return score; }
    public Long endorsedBy() { return endorsedBy; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Instant deletedAt() { return deletedAt; }
    public long version() { return version; }
}
