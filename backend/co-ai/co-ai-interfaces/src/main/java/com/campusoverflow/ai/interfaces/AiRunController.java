package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.AiInferenceClient;
import com.campusoverflow.ai.application.AiQuotaView;
import com.campusoverflow.ai.application.AiRunService;
import com.campusoverflow.ai.application.AiRunView;
import com.campusoverflow.ai.application.ReviewTaskService;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.domain.NotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 任务 REST 端点（默认 authenticated，细粒度授权在应用层）。
 * 发起后 Java 经 REST 通道调 Python 推理子脑（异步），结果经 MCP 唯一写入口回写终审。
 */
@Tag(name = "AI 任务 AI Runs")
@RestController
public class AiRunController {

    private final AiRunService runs;
    private final AiInferenceClient inference;
    private final QaQueryApi qa;
    private final ReviewTaskService reviews;

    public AiRunController(AiRunService runs, AiInferenceClient inference, QaQueryApi qa,
                           ReviewTaskService reviews) {
        this.runs = runs;
        this.inference = inference;
        this.qa = qa;
        this.reviews = reviews;
    }

    @Operation(summary = "发起 AI 生成（课程成员；同问题版本幂等）")
    @PostMapping("/api/v1/questions/{questionId}/ai-runs")
    public ResponseEntity<AiRunView> enqueue(@Parameter(hidden = true) Actor actor,
                                             @PathVariable long questionId) {
        AiRunView view = runs.enqueue(actor, questionId);
        // 事务已提交，事务外发起推理；失败置 FAILED 后原样抛出（全局异常处理器转 5xx）。
        // 问题标题随 dispatch 下发，供 Python 作检索 query 与生成 prompt 上下文。
        String title = qa.findQuestion(view.questionId())
                .orElseThrow(() -> new NotFoundException("AI-4006", "问题不存在")).title();
        try {
            inference.dispatch(view.id(), view.questionId(), view.courseId(), view.questionVersion(),
                    view.requesterId(), title);
            runs.markRunning(view.id());
        } catch (RuntimeException e) {
            runs.fail(view.id());
            throw e;
        }
        return ResponseEntity.accepted().body(view);
    }

    @Operation(summary = "查询 AI 生成计费额度（前 3 次免费，之后每次 5 积分）")
    @GetMapping("/api/v1/questions/{questionId}/ai-runs/quota")
    public AiQuotaView quota(@Parameter(hidden = true) Actor actor, @PathVariable long questionId) {
        return runs.quota(actor, questionId);
    }

    @Operation(summary = "查询 AI 任务状态（请求者本人或课程教师/管理员）")
    @GetMapping("/api/v1/ai-runs/{id}")
    public AiRunView get(@Parameter(hidden = true) Actor actor, @PathVariable long id) {
        return runs.get(actor, id);
    }

    @Operation(summary = "对已发布的 AI 辅助回答反馈（生成 AI_FEEDBACK 审核任务，不直接改分）")
    @PostMapping("/api/v1/ai-runs/{id}/feedback")
    public ResponseEntity<Map<String, Long>> feedback(@Parameter(hidden = true) Actor actor,
                                                      @PathVariable long id,
                                                      @RequestBody FeedbackRequest req) {
        long taskId = reviews.feedback(actor, id, req.comment());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("taskId", taskId));
    }

    public record FeedbackRequest(String comment) {
    }
}
