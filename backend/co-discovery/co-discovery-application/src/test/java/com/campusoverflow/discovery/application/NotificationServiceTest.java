package com.campusoverflow.discovery.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.discovery.application.fake.DiscoveryFixtures;
import com.campusoverflow.discovery.application.fake.DiscoveryFixtures.InMemoryNotifications;
import com.campusoverflow.discovery.domain.notification.Notification;
import com.campusoverflow.discovery.domain.notification.NotificationType;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import org.junit.jupiter.api.Test;

class NotificationServiceTest {

    private final InMemoryNotifications notifications = new InMemoryNotifications();
    private final NotificationService service = new NotificationService(notifications,
            new DiscoveryFixtures.StubQa(), new DiscoveryFixtures.StubIdentity());

    private final Actor owner = new Actor(2, "小红", Role.STUDENT);
    private final Actor other = new Actor(3, "小明", Role.STUDENT);

    @Test
    void listMapsNotifications() {
        notifications.save(Notification.create(2, NotificationType.ANSWER_ACCEPTED, "标题", "/q/10", "e1",
                DiscoveryFixtures.NOW));

        assertThat(service.list(owner, new PageRequest(1, 20)).items())
                .extracting(NotificationView::type).containsExactly("ANSWER_ACCEPTED");
    }

    @Test
    void unreadCountAndMarkAllRead() {
        notifications.save(Notification.create(2, NotificationType.ANSWER_ACCEPTED, "t", "/q/10", "e1",
                DiscoveryFixtures.NOW));
        notifications.save(Notification.create(2, NotificationType.ANSWER_RECEIVED, "t", "/q/10", "e2",
                DiscoveryFixtures.NOW));

        assertThat(service.unreadCount(owner)).isEqualTo(2);
        assertThat(service.markAllRead(owner)).isEqualTo(2);
        assertThat(service.unreadCount(owner)).isZero();
    }

    @Test
    void markReadRejectsOtherRecipient() {
        Notification notification = Notification.create(2, NotificationType.ANSWER_ACCEPTED, "t", "/q/10", "e1",
                DiscoveryFixtures.NOW);
        notifications.save(notification);

        assertThatThrownBy(() -> service.markRead(other, notification.id()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void markReadUnknownThrowsNotFound() {
        assertThatThrownBy(() -> service.markRead(owner, 999)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void questionLinksAreAccessibleForExistingPublicQuestion() {
        DiscoveryFixtures.StubQa qa = new DiscoveryFixtures.StubQa().question(10, null, false);
        NotificationService withQa = new NotificationService(notifications, qa, new DiscoveryFixtures.StubIdentity());
        notifications.save(Notification.create(2, NotificationType.ANSWER_ACCEPTED, "t", "/questions/10", "e1",
                DiscoveryFixtures.NOW));

        assertThat(withQa.list(owner, new PageRequest(1, 20)).items().get(0).accessible()).isTrue();
    }

    @Test
    void deletedQuestionLinkIsInaccessible() {
        DiscoveryFixtures.StubQa qa = new DiscoveryFixtures.StubQa().question(10, null, true);
        NotificationService withQa = new NotificationService(notifications, qa, new DiscoveryFixtures.StubIdentity());
        notifications.save(Notification.create(2, NotificationType.ANSWER_ACCEPTED, "t", "/questions/10", "e1",
                DiscoveryFixtures.NOW));

        assertThat(withQa.list(owner, new PageRequest(1, 20)).items().get(0).accessible()).isFalse();
    }

    @Test
    void courseQuestionLinkRequiresMembership() {
        DiscoveryFixtures.StubQa qa = new DiscoveryFixtures.StubQa().question(10, 1L, false);
        DiscoveryFixtures.StubIdentity identity = new DiscoveryFixtures.StubIdentity().member(2, 1L);
        NotificationService memberService = new NotificationService(notifications, qa, identity);
        notifications.save(Notification.create(2, NotificationType.ANSWER_ACCEPTED, "t", "/questions/10", "e1",
                DiscoveryFixtures.NOW));
        notifications.save(Notification.create(3, NotificationType.ANSWER_ACCEPTED, "t", "/questions/10", "e2",
                DiscoveryFixtures.NOW));

        assertThat(memberService.list(owner, new PageRequest(1, 20)).items().get(0).accessible()).isTrue();
        assertThat(memberService.list(other, new PageRequest(1, 20)).items().get(0).accessible()).isFalse();
    }

    @Test
    void missingQuestionLinkIsInaccessible() {
        NotificationService withQa = new NotificationService(notifications, new DiscoveryFixtures.StubQa(),
                new DiscoveryFixtures.StubIdentity());
        notifications.save(Notification.create(2, NotificationType.ANSWER_ACCEPTED, "t", "/questions/77", "e1",
                DiscoveryFixtures.NOW));

        assertThat(withQa.list(owner, new PageRequest(1, 20)).items().get(0).accessible()).isFalse();
    }

    @Test
    void userLinksAndCourseLinksAreJudgedByMembership() {
        DiscoveryFixtures.StubIdentity identity = new DiscoveryFixtures.StubIdentity().member(2, 7L);
        NotificationService withIdentity = new NotificationService(notifications, new DiscoveryFixtures.StubQa(),
                identity);
        notifications.save(Notification.create(2, NotificationType.BADGE_AWARDED, "t", "/users/2/reputation", "e1",
                DiscoveryFixtures.NOW));
        notifications.save(Notification.create(2, NotificationType.MEMBER_REMOVED, "t", "/courses/7", "e2",
                DiscoveryFixtures.NOW));
        notifications.save(Notification.create(2, NotificationType.MEMBER_REMOVED, "t", "/courses/8", "e3",
                DiscoveryFixtures.NOW));

        var items = withIdentity.list(owner, new PageRequest(1, 20)).items();
        assertThat(items).extracting(NotificationView::accessible).containsExactly(true, true, false);
    }
}
