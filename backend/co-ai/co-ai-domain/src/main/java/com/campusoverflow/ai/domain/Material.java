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
    private final int versionNo;
    private final String sourceHash;
    private final long replacesId;
    private MaterialStatus status;
    private Instant validFrom;
    private Instant validTo;
    private final Instant createdAt;

    private Material(long id, long courseId, String title, String contentType, String storagePath,
                     long uploaderId, int versionNo, String sourceHash, long replacesId,
                     MaterialStatus status, Instant validFrom, Instant validTo, Instant createdAt) {
        this.id = id;
        this.courseId = courseId;
        this.title = title;
        this.contentType = contentType;
        this.storagePath = storagePath;
        this.uploaderId = uploaderId;
        this.versionNo = versionNo;
        this.sourceHash = sourceHash;
        this.replacesId = replacesId;
        this.status = status;
        this.validFrom = validFrom;
        this.validTo = validTo;
        this.createdAt = createdAt;
    }

    /** 新建资料版本：初始 UPLOADED（兼容旧调用：版本 1、无来源哈希、不替换任何版本）。 */
    public static Material upload(long id, long courseId, String title, String contentType,
                                  String storagePath, long uploaderId, Instant now) {
        return upload(id, courseId, title, contentType, storagePath, uploaderId,
                1, null, 0, now);
    }

    /** 新建资料版本（B10-1）：可指定版本、来源哈希与被替换版本。 */
    public static Material upload(long id, long courseId, String title, String contentType,
                                  String storagePath, long uploaderId, int versionNo,
                                  String sourceHash, long replacesId, Instant now) {
        if (versionNo < 1) {
            throw new BusinessRuleException("AI-4001", "版本号必须大于 0");
        }
        if (replacesId < 0) {
            throw new BusinessRuleException("AI-4001", "被替换版本 ID 不能为负");
        }
        return new Material(
                id,
                courseId,
                Guard.requireText(title, 1, 200, "AI-4001", "标题"),
                Guard.requireText(contentType, 1, 100, "AI-4001", "内容类型"),
                Guard.requireText(storagePath, 1, 500, "AI-4001", "存储路径"),
                uploaderId,
                versionNo,
                sourceHash,
                replacesId,
                MaterialStatus.UPLOADED,
                null,
                null,
                Guard.requireNonNull(now, "AI-4001", "创建时间"));
    }

    /** 持久化重建（兼容旧签名）。 */
    public static Material reconstitute(long id, long courseId, String title, String contentType,
                                        String storagePath, long uploaderId, MaterialStatus status, Instant createdAt) {
        return reconstitute(id, courseId, title, contentType, storagePath, uploaderId,
                1, null, 0, status, null, null, createdAt);
    }

    /** 持久化重建（B10-1 完整字段）。 */
    public static Material reconstitute(long id, long courseId, String title, String contentType,
                                        String storagePath, long uploaderId, int versionNo,
                                        String sourceHash, long replacesId, MaterialStatus status,
                                        Instant validFrom, Instant validTo, Instant createdAt) {
        return new Material(id, courseId, title, contentType, storagePath, uploaderId,
                versionNo, sourceHash, replacesId, status, validFrom, validTo, createdAt);
    }

    /** 基于当前版本派生新版本：版本号递增，指向当前版本；状态回到 UPLOADED。 */
    public Material newVersion(long newId, String newStoragePath, String newSourceHash, Instant now) {
        if (replacesId != 0) {
            throw new BusinessRuleException("AI-4002", "只能从有效版本派生新版本");
        }
        return upload(newId, courseId, title, contentType, newStoragePath, uploaderId,
                versionNo + 1, newSourceHash, id, now);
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
        this.validFrom = Instant.now();
    }

    /** 发布新版本并令旧版本失效（B10-1）。 */
    public void publishReplacing(Material previous, Instant now) {
        requireStatus(MaterialStatus.READY, "AI-4002", "仅就绪的资料可发布");
        if (previous == null || previous.id() != replacesId) {
            throw new BusinessRuleException("AI-4002", "被替换版本与当前资料不匹配");
        }
        previous.expire(now);
        this.status = MaterialStatus.PUBLISHED;
        this.validFrom = Guard.requireNonNull(now, "AI-4002", "发布时间");
    }

    public void disable() {
        disable(Instant.now());
    }

    /** 停用并标记失效时间（B10-1）：失效后不再作为新回答证据。 */
    public void disable(Instant now) {
        if (!status.isUsableAsSource()) {
            throw new BusinessRuleException("AI-4002", "仅就绪/已发布的资料可停用");
        }
        this.status = MaterialStatus.DISABLED;
        expire(now);
    }

    /** 标记来源失效：已发布答案据此进入来源失效复核（B10-3）。 */
    public void expire(Instant now) {
        if (status == MaterialStatus.UPLOADED || status == MaterialStatus.PROCESSING) {
            throw new BusinessRuleException("AI-4002", "未就绪资料不能标记失效");
        }
        if (this.validTo == null) {
            this.validTo = Guard.requireNonNull(now, "AI-4002", "失效时间");
        }
    }

    /** 是否可作为新回答证据：状态可用且未失效。 */
    public boolean isUsable() {
        return status.isUsableAsSource() && validTo == null;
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
    public int versionNo() { return versionNo; }
    public String sourceHash() { return sourceHash; }
    public long replacesId() { return replacesId; }
    public MaterialStatus status() { return status; }
    public Instant validFrom() { return validFrom; }
    public Instant validTo() { return validTo; }
    public Instant createdAt() { return createdAt; }
}
