package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.MaterialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
}
