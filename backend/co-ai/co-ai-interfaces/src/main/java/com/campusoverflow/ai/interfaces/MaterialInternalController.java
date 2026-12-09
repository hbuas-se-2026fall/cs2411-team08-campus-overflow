package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.ChunkMeta;
import com.campusoverflow.ai.application.MaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 供 Python 推理子脑回调的内部端点。由 InternalAuthFilter 用 CO_INTERNAL_TOKEN 守护
 * （/api/internal/** 不接受浏览器直连）。P1：解析完成/失败的状态回写；
 * 真实解析由 Python 执行，Java 只做状态真相源。
 */
@Tag(name = "资料内部回调 Internal Material Callbacks")
@RestController
public class MaterialInternalController {

    private final MaterialService materials;

    public MaterialInternalController(MaterialService materials) {
        this.materials = materials;
    }

    @Operation(summary = "解析成功：资料置为 READY")
    @PostMapping("/api/internal/materials/{id}/ready")
    public void markReady(@PathVariable long id) {
        materials.markReady(id);
    }

    @Operation(summary = "解析失败：资料置为 FAILED（可重试）")
    @PostMapping("/api/internal/materials/{id}/failed")
    public void markFailed(@PathVariable long id) {
        materials.markFailed(id);
    }

    @Operation(summary = "B09：登记分块元数据（先删旧再插新），返回自增块 ID 供写 Qdrant payload")
    @PostMapping("/api/internal/materials/{id}/chunks")
    public List<Long> saveChunks(@PathVariable long id, @RequestBody @NotNull List<ChunkRequest> chunks) {
        int versionNo = chunks.isEmpty() || chunks.get(0).materialVersion() == null
                ? 1 : chunks.get(0).materialVersion();
        String sourceHash = chunks.isEmpty() ? null : chunks.get(0).sourceHash();
        long courseId = chunks.isEmpty() ? 0 : chunks.get(0).courseId();
        return materials.replaceChunks(id, courseId, versionNo, sourceHash, chunks.stream()
                .map(r -> new ChunkMeta(r.index(), r.content(), r.chapter(), r.pageNo(),
                        r.startOffset(), r.endOffset(), r.tokenCount()))
                .toList());
    }

    @Operation(summary = "B10-1：资料失效时由 Python 清理对应 Qdrant 向量")
    @PostMapping("/api/internal/materials/{id}/dispose")
    public void dispose(@PathVariable long id, @RequestBody @NotNull DisposeRequest req) {
        materials.disposeForMaintenance(id, req.courseId());
    }

    public record ChunkRequest(int index, String content, String chapter, Integer pageNo,
                               Integer startOffset, Integer endOffset, int tokenCount,
                               Integer materialVersion, String sourceHash, Long courseId) {

        /** 兼容 B09 调用（无版本字段）。 */
        public ChunkRequest(int index, String content, String chapter, Integer pageNo,
                            Integer startOffset, Integer endOffset, int tokenCount) {
            this(index, content, chapter, pageNo, startOffset, endOffset, tokenCount, null, null, null);
        }
    }

    public record DisposeRequest(long courseId) {
    }
}
