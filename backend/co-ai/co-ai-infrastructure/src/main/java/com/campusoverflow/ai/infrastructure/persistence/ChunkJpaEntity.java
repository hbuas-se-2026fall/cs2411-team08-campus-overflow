package com.campusoverflow.ai.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** ai_chunk 持久化模型（B09 新增写入方；向量本体在 Qdrant，此处只存引用定位元数据）。 */
@Entity
@Table(name = "ai_chunk")
public class ChunkJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "material_id", nullable = false)
    private long materialId;

    @Column(name = "course_id", nullable = false)
    private long courseId;

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(length = 200)
    private String chapter;

    @Column(name = "page_no")
    private Integer pageNo;

    @Column(name = "start_offset")
    private Integer startOffset;

    @Column(name = "end_offset")
    private Integer endOffset;

    @Column(name = "token_count", nullable = false)
    private int tokenCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ChunkJpaEntity() {
    }

    public ChunkJpaEntity(long materialId, long courseId, int chunkIndex, String content, String chapter,
                          Integer pageNo, Integer startOffset, Integer endOffset, int tokenCount,
                          Instant createdAt) {
        this.materialId = materialId;
        this.courseId = courseId;
        this.chunkIndex = chunkIndex;
        this.content = content;
        this.chapter = chapter;
        this.pageNo = pageNo;
        this.startOffset = startOffset;
        this.endOffset = endOffset;
        this.tokenCount = tokenCount;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public long getMaterialId() { return materialId; }
    public int getChunkIndex() { return chunkIndex; }
}
