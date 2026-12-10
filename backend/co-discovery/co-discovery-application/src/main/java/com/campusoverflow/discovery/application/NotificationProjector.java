package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.domain.notification.MentionParser;
import com.campusoverflow.discovery.domain.notification.Notification;
import com.campusoverflow.discovery.domain.notification.NotificationRepository;
import com.campusoverflow.discovery.domain.notification.NotificationType;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.identity.api.UserSummary;
import com.campusoverflow.identity.api.event.MemberRemovedEvent;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.qa.api.QuestionRef;
import com.campusoverflow.qa.api.event.AnswerAcceptedEvent;
import com.campusoverflow.qa.api.event.AnswerEndorsedEvent;
import com.campusoverflow.qa.api.event.AnswerEndorsementRevokedEvent;
import com.campusoverflow.qa.api.event.AnswerSubmittedEvent;
import com.campusoverflow.qa.api.event.AnswerUnacceptedEvent;
import com.campusoverflow.qa.api.event.CommentPostedEvent;
import com.campusoverflow.qa.api.event.QuestionMergedEvent;
import com.campusoverflow.reputation.api.event.BadgeAwardedEvent;
import com.campusoverflow.reputation.api.event.BountyAwardedEvent;
import java.util.Set;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 通知中心：把上游事件转换为站内通知。幂等键 (sourceEventId, recipientId)。 */
@Component
public class NotificationProjector {

    private final NotificationRepository notifications;
    private final IdentityApi identity;
    private final QaQueryApi qa;

    public NotificationProjector(NotificationRepository notifications, IdentityApi identity, QaQueryApi qa) {
        this.notifications = notifications;
        this.identity = identity;
        this.qa = qa;
    }

    @EventListener
    @Transactional
    public void on(AnswerSubmittedEvent e) {
        notify(e.questionAuthorId(), NotificationType.ANSWER_RECEIVED, name(e.answerAuthorId()) + " 回答了你的问题",
                "/questions/" + e.questionId(), e.eventId(), e.occurredAt());
    }

    @EventListener
    @Transactional
    public void on(AnswerAcceptedEvent e) {
        notify(e.answerAuthorId(), NotificationType.ANSWER_ACCEPTED, "你的回答被采纳",
                "/questions/" + e.questionId(), e.eventId(), e.occurredAt());
    }

    @EventListener
    @Transactional
    public void on(AnswerEndorsedEvent e) {
        notify(e.answerAuthorId(), NotificationType.ANSWER_ENDORSED, "你的回答获得教师认证",
                "/questions/" + e.questionId(), e.eventId(), e.occurredAt());
    }

    /** 采纳撤销通知（B07 补全）。 */
    @EventListener
    @Transactional
    public void on(AnswerUnacceptedEvent e) {
        notify(e.answerAuthorId(), NotificationType.ANSWER_UNACCEPTED, "你的回答被撤销采纳",
                "/questions/" + e.questionId(), e.eventId(), e.occurredAt());
    }

    /** 教师认证撤销通知（B07 补全）。 */
    @EventListener
    @Transactional
    public void on(AnswerEndorsementRevokedEvent e) {
        notify(e.answerAuthorId(), NotificationType.ENDORSEMENT_REVOKED, "你的回答的教师认证被撤销",
                "/questions/" + e.questionId(), e.eventId(), e.occurredAt());
    }

    /** 成员被移出课程通知（B07 补全，D2）。 */
    @EventListener
    @Transactional
    public void on(MemberRemovedEvent e) {
        notify(e.userId(), NotificationType.MEMBER_REMOVED, "你已被移出课程 " + e.courseName(),
                "/courses/" + e.courseId(), e.eventId(), e.occurredAt());
    }

    @EventListener
    @Transactional
    public void on(CommentPostedEvent e) {
        for (String nickname : MentionParser.extract(e.body())) {
            identity.findByDisplayName(nickname)
                    .filter(user -> user.id() != e.authorId())
                    .ifPresent(user -> notify(user.id(), NotificationType.MENTIONED,
                            name(e.authorId()) + " 在评论中提到了你", "/questions/" + e.questionId(), e.eventId(),
                            e.occurredAt()));
        }
    }

    @EventListener
    @Transactional
    public void on(BountyAwardedEvent e) {
        notify(e.winnerId(), NotificationType.BOUNTY_AWARDED, "你赢得了悬赏 " + e.points() + " 积分",
                "/questions/" + e.questionId(), e.eventId(), e.occurredAt());
    }

    @EventListener
    @Transactional
    public void on(BadgeAwardedEvent e) {
        notify(e.userId(), NotificationType.BADGE_AWARDED, "获得新徽章：" + e.badgeName(),
                "/users/" + e.userId() + "/reputation", e.eventId(), e.occurredAt());
    }

    /**
     * 合并通知只发给源题作者：他是「自己的问题被并走」的唯一相关方。
     * 目标题作者与原题回答者不通知——回答是整段搬过去的，重复通知只会制造噪声。
     */
    @EventListener
    @Transactional
    public void on(QuestionMergedEvent e) {
        notify(e.sourceAuthorId(), NotificationType.QUESTION_MERGED,
                "你的问题已合并到 #" + e.targetQuestionId() + "，回答与投票已一并迁移",
                "/questions/" + e.targetQuestionId(), e.eventId(), e.occurredAt());
    }

    private void notify(long recipientId, NotificationType type, String title, String link, String eventId,
                        java.time.Instant at) {
        if (notifications.exists(eventId, recipientId)) {
            return;
        }
        notifications.save(Notification.create(recipientId, type, title, link, eventId, at));
    }

    private String name(long userId) {
        return identity.findUser(userId).map(UserSummary::displayName).orElse("某用户");
    }
}
