package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/**
 * 课程资料版本聚合。资料按版本管理：任务绑定版本而非资料 ID，新版本处理中保留旧有效版本。
 * 领域层纯 Java（FF-1），不依赖任何框架。
 */
public class Material {

    private final long id;
    private final long courseId;
    private final String title;
    private final String contentType;
    private final String storagePath;
    private final long uploaderId;
    private MaterialStatus status;
    private final Instant createdAt;

    private Material(long id, long courseId, String title, String contentType, String storagePath,
                     long uploaderId, MaterialStatus status, Instant createdAt) {
        this.id = id;
        this.courseId = courseId;
        this.title = title;
        this.contentType = contentType;
        this.storagePath = storagePath;
        this.uploaderId = uploaderId;
        this.status = status;
        this.createdAt = createdAt;
    }

    /** 新建资料版本：初始 UPLOADED。 */
    public static Material upload(long id, long courseId, String title, String contentType,
                                  String storagePath, long uploaderId, Instant now) {
        return new Material(
                id,
                courseId,
                Guard.requireText(title, 1, 200, "AI-4001", "标题"),
                Guard.requireText(contentType, 1, 100, "AI-4001", "内容类型"),
                Guard.requireText(storagePath, 1, 500, "AI-4001", "存储路径"),
                uploaderId,
                MaterialStatus.UPLOADED,
                Guard.requireNonNull(now, "AI-4001", "创建时间"));
    }

    /** 持久化重建。 */
    public static Material reconstitute(long id, long courseId, String title, String contentType,
                                        String storagePath, long uploaderId, MaterialStatus status, Instant createdAt) {
        return new Material(id, courseId, title, contentType, storagePath, uploaderId, status, createdAt);
    }

    public void startProcessing() {
        status.requireCanStartProcessing();
        this.status = MaterialStatus.PROCESSING;
    }

    public void markReady() {
        requireStatus(MaterialStatus.PROCESSING, "AI-4002", "仅处理中的资料可标记就绪");
        this.status = MaterialStatus.READY;
    }

    public void markFailed() {
        if (status != MaterialStatus.PROCESSING) {
            throw new BusinessRuleException("AI-4002", "仅处理中的资料可标记失败");
        }
        this.status = MaterialStatus.FAILED;
    }

    public void publish() {
        requireStatus(MaterialStatus.READY, "AI-4002", "仅就绪的资料可发布");
        this.status = MaterialStatus.PUBLISHED;
    }

    public void disable() {
        if (!status.isUsableAsSource()) {
            throw new BusinessRuleException("AI-4002", "仅就绪/已发布的资料可停用");
        }
        this.status = MaterialStatus.DISABLED;
    }

    private void requireStatus(MaterialStatus expected, String code, String message) {
        if (status != expected) {
            throw new BusinessRuleException(code, message);
        }
    }

    public long id() { return id; }
    public long courseId() { return courseId; }
    public String title() { return title; }
    public String contentType() { return contentType; }
    public String storagePath() { return storagePath; }
    public long uploaderId() { return uploaderId; }
    public MaterialStatus status() { return status; }
    public Instant createdAt() { return createdAt; }
}
