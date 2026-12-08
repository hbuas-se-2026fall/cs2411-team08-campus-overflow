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
        Instant createdAt,
        int versionNo,
        String sourceHash,
        long replacesId,
        Instant validFrom,
        Instant validTo) {

    /** 兼容旧调用（B10 前的 7 字段投影）。 */
    public MaterialView(long id, long courseId, String title, String contentType,
                        String status, long uploaderId, Instant createdAt) {
        this(id, courseId, title, contentType, status, uploaderId, createdAt, 1, null, 0, null, null);
    }
}
