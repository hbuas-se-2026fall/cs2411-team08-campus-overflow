package com.campusoverflow.ai.application;

import java.time.Instant;

/** 资料查询视图（对接口层暴露的只读投影）。 */
public record MaterialView(
        long id,
        long courseId,
        String title,
        String contentType,
        String status,
        long uploaderId,
        Instant createdAt) {
}
