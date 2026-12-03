package com.campusoverflow.discovery.domain.notification;

import java.util.Optional;

/**
 * 通知链接解析（B07）：用于列表返回时判定目标是否仍可达（accessible 标记）。
 * 站内链接只有三种形态：/questions/{id}、/courses/{id}、其他（如 /users/{id}/reputation，恒可达）。
 */
public final class NotificationLink {

    public enum Kind { QUESTION, COURSE, OTHER }

    private final Kind kind;
    private final long refId;

    private NotificationLink(Kind kind, long refId) {
        this.kind = kind;
        this.refId = refId;
    }

    public static NotificationLink parse(String link) {
        if (link == null) {
            return new NotificationLink(Kind.OTHER, 0);
        }
        Optional<Long> id = idAfter(link, "/questions/");
        if (id.isPresent()) {
            return new NotificationLink(Kind.QUESTION, id.get());
        }
        id = idAfter(link, "/courses/");
        if (id.isPresent()) {
            return new NotificationLink(Kind.COURSE, id.get());
        }
        return new NotificationLink(Kind.OTHER, 0);
    }

    private static Optional<Long> idAfter(String link, String prefix) {
        if (!link.startsWith(prefix)) {
            return Optional.empty();
        }
        String rest = link.substring(prefix.length());
        int end = rest.indexOf('/');
        String idPart = end < 0 ? rest : rest.substring(0, end);
        try {
            return Optional.of(Long.parseLong(idPart));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public Kind kind() {
        return kind;
    }

    public long refId() {
        return refId;
    }
}
