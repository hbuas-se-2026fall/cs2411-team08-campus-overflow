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

    protected MaterialJpaEntity() {
    }

    public MaterialJpaEntity(long courseId, String title, String contentType, String storagePath,
                             long uploaderId, MaterialStatus status, Instant createdAt) {
        this.courseId = courseId;
        this.title = title;
        this.contentType = contentType;
        this.storagePath = storagePath;
        this.uploaderId = uploaderId;
        this.status = status.name();
        this.createdAt = createdAt;
    }

    public static MaterialJpaEntity from(Material m) {
        // id<=0 表示新建（insert 后回填）；否则必须带 id，否则状态回写会变成重复插入
        // （B09 联调修复：markReady/markFailed 曾每次都插新行）
        if (m.id() <= 0) {
            return new MaterialJpaEntity(m.courseId(), m.title(), m.contentType(), m.storagePath(),
                    m.uploaderId(), m.status(), m.createdAt());
        }
        MaterialJpaEntity entity = new MaterialJpaEntity(m.courseId(), m.title(), m.contentType(), m.storagePath(),
                m.uploaderId(), m.status(), m.createdAt());
        entity.id = m.id();
        return entity;
    }

    public Material toDomain() {
        return Material.reconstitute(id, courseId, title, contentType, storagePath, uploaderId,
                MaterialStatus.valueOf(status), createdAt);
    }

    public Long getId() { return id; }
    public long getCourseId() { return courseId; }
    public String getTitle() { return title; }
    public String getContentType() { return contentType; }
    public String getStoragePath() { return storagePath; }
    public long getUploaderId() { return uploaderId; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
