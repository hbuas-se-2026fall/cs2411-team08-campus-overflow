package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.campusoverflow.discovery.application.fake.DiscoveryFixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.InMemoryNotifications;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubIdentity;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.StubQa;
import com.campusoverflow.discovery.domain.notification.Notification;
import com.campusoverflow.discovery.domain.notification.NotificationType;
import com.campusoverflow.qa.api.event.AnswerAcceptedEvent;
import com.campusoverflow.qa.api.event.CommentPostedEvent;
import com.campusoverflow.qa.api.event.QuestionMergedEvent;
import com.campusoverflow.reputation.api.event.BadgeAwardedEvent;
import com.campusoverflow.shared.security.Role;
import org.junit.jupiter.api.Test;

class NotificationProjectorTest {

    private final InMemoryNotifications notifications = new InMemoryNotifications();
    private final StubIdentity identity = new StubIdentity();
    private final StubQa qa = new StubQa();
    private final NotificationProjector projector = new NotificationProjector(notifications, identity, qa);

    @Test
    void acceptedNotifiesAnswerAuthorOnce() {
        identity.user(2, "小红", Role.STUDENT);
        AnswerAcceptedEvent event = new AnswerAcceptedEvent("e1", DiscoveryFixtures.NOW, 50, 10, 2, 1, 1, "标题");

        projector.on(event);
        projector.on(event);

        assertThat(notifications.items).hasSize(1);
        assertThat(notifications.items.get(0).type()).isEqualTo(NotificationType.ANSWER_ACCEPTED);
        assertThat(notifications.items.get(0).recipientId()).isEqualTo(2);
    }

    @Test
    void mentionNotifiesOthersButNotSelf() {
        identity.user(2, "小红", Role.STUDENT).user(1, "小明", Role.STUDENT);

        projector.on(new CommentPostedEvent("c1", DiscoveryFixtures.NOW, 1, 10, 2, "感谢 @小明，@小红 也看看"));

        assertThat(notifications.items).hasSize(1);
        assertThat(notifications.items.get(0).recipientId()).isEqualTo(1);
        assertThat(notifications.items.get(0).type()).isEqualTo(NotificationType.MENTIONED);
    }

    @Test
    void badgeAwardedNotifiesUser() {
        projector.on(new BadgeAwardedEvent("b1", DiscoveryFixtures.NOW, 2, "FIRST_ACCEPTED", "初露锋芒"));

        assertThat(notifications.items).extracting(Notification::recipientId).containsExactly(2L);
    }

    @Test
    void unacceptedNotifiesAnswerAuthorIdempotently() {
        com.campusoverflow.qa.api.event.AnswerUnacceptedEvent event =
                new com.campusoverflow.qa.api.event.AnswerUnacceptedEvent("u1", DiscoveryFixtures.NOW, 50, 10, 2, 1, 1,
                        "标题");

        projector.on(event);
        projector.on(event);

        assertThat(notifications.items).hasSize(1);
        assertThat(notifications.items.get(0).type()).isEqualTo(NotificationType.ANSWER_UNACCEPTED);
        assertThat(notifications.items.get(0).recipientId()).isEqualTo(2);
        assertThat(notifications.items.get(0).link()).isEqualTo("/questions/10");
    }

    @Test
    void endorsementRevokedNotifiesAnswerAuthor() {
        com.campusoverflow.qa.api.event.AnswerEndorsementRevokedEvent event =
                new com.campusoverflow.qa.api.event.AnswerEndorsementRevokedEvent("r1", DiscoveryFixtures.NOW, 50, 10,
                        2, 1, "MANUAL", 1);

        projector.on(event);

        assertThat(notifications.items).hasSize(1);
        assertThat(notifications.items.get(0).type()).isEqualTo(NotificationType.ENDORSEMENT_REVOKED);
        assertThat(notifications.items.get(0).recipientId()).isEqualTo(2);
    }

    @Test
    void memberRemovedNotifiesRemovedUserWithCourseName() {
        com.campusoverflow.identity.api.event.MemberRemovedEvent event =
                new com.campusoverflow.identity.api.event.MemberRemovedEvent("m1", DiscoveryFixtures.NOW, 7, "数据结构",
                        3, 1);

        projector.on(event);

        assertThat(notifications.items).hasSize(1);
        assertThat(notifications.items.get(0).type()).isEqualTo(NotificationType.MEMBER_REMOVED);
        assertThat(notifications.items.get(0).recipientId()).isEqualTo(3);
        assertThat(notifications.items.get(0).title()).isEqualTo("你已被移出课程 数据结构");
        assertThat(notifications.items.get(0).link()).isEqualTo("/courses/7");
    }

    /** B13：只通知源题作者，且跳转目标是保留的问题。 */
    @Test
    void questionMergedNotifiesSourceAuthorOnlyOnce() {
        QuestionMergedEvent event = new QuestionMergedEvent("mg1", DiscoveryFixtures.NOW, 10, 11, 2, 3, 9, 2, 1, 1, 1);

        projector.on(event);
        projector.on(event);

        assertThat(notifications.items).hasSize(1);
        assertThat(notifications.items.get(0).type()).isEqualTo(NotificationType.QUESTION_MERGED);
        assertThat(notifications.items.get(0).recipientId()).isEqualTo(2);
        assertThat(notifications.items.get(0).title()).contains("#11");
        assertThat(notifications.items.get(0).link()).isEqualTo("/questions/11");
    }
}
