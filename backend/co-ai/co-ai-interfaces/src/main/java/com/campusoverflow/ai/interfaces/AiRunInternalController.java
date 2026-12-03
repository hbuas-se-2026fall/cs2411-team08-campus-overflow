package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.AiRunService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 供 Python 推理子脑回调的内部端点。由 InternalAuthFilter 用 CO_INTERNAL_TOKEN 守护。
 * 推理成功走 MCP 唯一写入口（submit_answer_draft 终审），本控制器只承载失败回写。
 */
@Tag(name = "AI 任务内部回调 Internal AI Run Callbacks")
@RestController
public class AiRunInternalController {

    private final AiRunService runs;

    public AiRunInternalController(AiRunService runs) {
        this.runs = runs;
    }

    @Operation(summary = "推理失败：任务置 FAILED（终态）")
    @PostMapping("/api/internal/ai-runs/{id}/fail")
    public void fail(@PathVariable long id) {
        runs.fail(id);
    }

    @Operation(summary = "结构化拒答：证据不足，任务置 INSUFFICIENT_EVIDENCE（终态，不落草稿）")
    @PostMapping("/api/internal/ai-runs/{id}/insufficient")
    public void insufficient(@PathVariable long id) {
        runs.insufficientEvidence(id);
    }
}
