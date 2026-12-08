package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.Material;
import com.campusoverflow.ai.domain.MaterialStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 资料版本持久化模型（与领域对象分离，ADR-008）。表名用 ai_ 前缀。 */
@Entity
@Table(name = "ai_material")
public class MaterialJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "storage_path", nullable = false, length = 500)
    private String storagePath;

    @Column(name = "uploader_id", nullable = false)
    private long uploaderId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "source_hash", length = 64)
    private String sourceHash;

    @Column(name = "replaces_id", nullable = false)
    private long replacesId;

    @Column(name = "valid_from")
    private Instant validFrom;

    @Column(name = "valid_to")
    private Instant validTo;

    protected MaterialJpaEntity() {
    }

    public MaterialJpaEntity(long courseId, String title, String contentType, String storagePath,
                             long uploaderId, MaterialStatus status, Instant createdAt) {
        this(courseId, title, contentType, storagePath, uploaderId, status, createdAt,
                1, null, 0, null, null);
    }

    public MaterialJpaEntity(long courseId, String title, String contentType, String storagePath,
                             long uploaderId, MaterialStatus status, Instant createdAt,
                             int versionNo, String sourceHash, long replacesId,
                             Instant validFrom, Instant validTo) {
        this.courseId = courseId;
        this.title = title;
        this.contentType = contentType;
        this.storagePath = storagePath;
        this.uploaderId = uploaderId;
        this.status = status.name();
        this.createdAt = createdAt;
        this.versionNo = versionNo;
        this.sourceHash = sourceHash;
        this.replacesId = replacesId;
        this.validFrom = validFrom;
        this.validTo = validTo;
    }

    public static MaterialJpaEntity from(Material m) {
        // id<=0 表示新建（insert 后回填）；否则必须带 id，否则状态回写会变成重复插入
        // （B09 联调修复：markReady/markFailed 曾每次都插新行）
        MaterialJpaEntity entity = new MaterialJpaEntity(m.courseId(), m.title(), m.contentType(), m.storagePath(),
                m.uploaderId(), m.status(), m.createdAt(), m.versionNo(), m.sourceHash(), m.replacesId(),
                m.validFrom(), m.validTo());
        entity.id = m.id() > 0 ? m.id() : null;
        return entity;
    }

    public Material toDomain() {
        return Material.reconstitute(id, courseId, title, contentType, storagePath, uploaderId,
                versionNo, sourceHash, replacesId, MaterialStatus.valueOf(status), validFrom, validTo, createdAt);
    }

    public Long getId() { return id; }
    public long getCourseId() { return courseId; }
    public String getTitle() { return title; }
    public String getContentType() { return contentType; }
    public String getStoragePath() { return storagePath; }
    public long getUploaderId() { return uploaderId; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public int getVersionNo() { return versionNo; }
    public String getSourceHash() { return sourceHash; }
    public long getReplacesId() { return replacesId; }
    public Instant getValidFrom() { return validFrom; }
    public Instant getValidTo() { return validTo; }
}
