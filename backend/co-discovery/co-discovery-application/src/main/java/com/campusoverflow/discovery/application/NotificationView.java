package com.campusoverflow.discovery.application;

import java.time.Instant;

/** 通知视图。accessible=false 表示链接目标已删除或当前用户无权访问（title 已泛化，不泄露摘要）。 */
public record NotificationView(long id, String type, String title, String link, boolean read, boolean accessible,
                               Instant createdAt) {
}
