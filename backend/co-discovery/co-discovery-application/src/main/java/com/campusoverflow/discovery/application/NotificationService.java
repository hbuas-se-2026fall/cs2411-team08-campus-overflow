package com.campusoverflow.discovery.application;

import com.campusoverflow.discovery.domain.notification.Notification;
import com.campusoverflow.discovery.domain.notification.NotificationLink;
import com.campusoverflow.discovery.domain.notification.NotificationRepository;
import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 用例：通知中心（列表、未读数、已读）。B07：列表带 accessible 标记，目标不可达不泄露。 */
@Service
public class NotificationService {

    private final NotificationRepository notifications;
    private final QaQueryApi qa;
    private final IdentityApi identity;

    public NotificationService(NotificationRepository notifications, QaQueryApi qa, IdentityApi identity) {
        this.notifications = notifications;
        this.qa = qa;
        this.identity = identity;
    }

    @Transactional(readOnly = true)
    public PageResult<NotificationView> list(Actor actor, PageRequest page) {
        return notifications.findByRecipient(actor.userId(), page)
                .map(n -> toView(n, actor));
    }

    @Transactional(readOnly = true)
    public long unreadCount(Actor actor) {
        return notifications.countUnread(actor.userId());
    }

    @Transactional
    public void markRead(Actor actor, long notificationId) {
        Notification notification = notifications.findById(notificationId)
                .orElseThrow(() -> new NotFoundException("DIS-3001", "通知不存在"));
        notification.markRead(actor.userId());
        notifications.save(notification);
    }

    @Transactional
    public int markAllRead(Actor actor) {
        return notifications.markAllRead(actor.userId());
    }

    private NotificationView toView(Notification n, Actor actor) {
        return new NotificationView(n.id(), n.type().name(), n.title(), n.link(), n.read(),
                accessible(n, actor), n.createdAt());
    }

    /**
     * 目标可达性：问题链接 → 问题存在、未删除且（若关联课程）当前用户是成员；
     * 课程链接 → 当前用户是成员或管理员；其他链接 → 恒可达。
     */
    private boolean accessible(Notification n, Actor actor) {
        NotificationLink link = NotificationLink.parse(n.link());
        return switch (link.kind()) {
            case QUESTION -> qa.findQuestion(link.refId())
                    .filter(q -> !q.deleted())
                    .filter(q -> q.courseId() == null || identity.isCourseMember(actor.userId(), q.courseId()))
                    .isPresent();
            case COURSE -> actor.isAdmin() || identity.isCourseMember(actor.userId(), link.refId());
            case OTHER -> true;
        };
    }
}
