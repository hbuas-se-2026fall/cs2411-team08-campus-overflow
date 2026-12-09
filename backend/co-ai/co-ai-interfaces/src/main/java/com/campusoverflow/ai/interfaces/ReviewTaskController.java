package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.ReviewActionCommand;
import com.campusoverflow.ai.application.ReviewResultView;
import com.campusoverflow.ai.application.ReviewTaskDetailView;
import com.campusoverflow.ai.application.ReviewTaskFilter;
import com.campusoverflow.ai.application.ReviewTaskService;
import com.campusoverflow.ai.application.ReviewTaskView;
import com.campusoverflow.ai.domain.ReviewTaskReason;
import com.campusoverflow.ai.domain.ReviewTaskStatus;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 教师审核队列 REST 端点（仅课程教师/助教/管理员，细粒度授权在应用层）。 */
@Tag(name = "AI 审核任务 Review Tasks")
@RestController
public class ReviewTaskController {

    private final ReviewTaskService reviews;

    public ReviewTaskController(ReviewTaskService reviews) {
        this.reviews = reviews;
    }

    @Operation(summary = "课程审核队列（支持状态/原因/优先级/等待时间过滤，分页）")
    @GetMapping("/api/v1/courses/{courseId}/review-tasks")
    public PageResult<ReviewTaskView> queue(@Parameter(hidden = true) Actor actor,
                                            @PathVariable long courseId,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String reason,
                                            @RequestParam(required = false) Integer minPriority,
                                            @RequestParam(required = false) Integer waitingHours,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        ReviewTaskFilter filter = new ReviewTaskFilter(
                parseEnum(ReviewTaskStatus.class, status),
                parseEnum(ReviewTaskReason.class, reason),
                minPriority, waitingHours);
        return reviews.queue(actor, courseId, filter, new PageRequest(page, size));
    }

    @Operation(summary = "审核任务详情（含草稿正文、引用与证据版本）")
    @GetMapping("/api/v1/review-tasks/{id}")
    public ReviewTaskDetailView detail(@Parameter(hidden = true) Actor actor, @PathVariable long id) {
        return reviews.detail(actor, id);
    }

    @Operation(summary = "领取审核任务（expectedVersion 乐观锁）")
    @PostMapping("/api/v1/review-tasks/{id}/claim")
    public ReviewTaskView claim(@Parameter(hidden = true) Actor actor, @PathVariable long id,
                                @RequestBody ClaimRequest req) {
        return reviews.claim(actor, id, req.expectedVersion());
    }

    @Operation(summary = "处理审核任务（APPROVE / EDIT_AND_APPROVE / REJECT；治理任务另支持 HIDE / RESTORE / MODERATE_KEEP）")
    @PostMapping("/api/v1/review-tasks/{id}/actions")
    public ReviewResultView act(@Parameter(hidden = true) Actor actor, @PathVariable long id,
                                @RequestBody ReviewActionCommand cmd) {
        return reviews.act(actor, id, cmd);
    }

    @Operation(summary = "请求补充材料（→ WAITING_INFO）")
    @PostMapping("/api/v1/review-tasks/{id}/request-info")
    public ReviewResultView requestInfo(@Parameter(hidden = true) Actor actor, @PathVariable long id,
                                        @RequestBody RequestInfoRequest req) {
        return reviews.requestInfo(actor, id, req.expectedVersion(), req.comment());
    }

    @Operation(summary = "补充到位后重新处理（WAITING_INFO → IN_PROGRESS）")
    @PostMapping("/api/v1/review-tasks/{id}/reopen")
    public ReviewResultView reopen(@Parameter(hidden = true) Actor actor, @PathVariable long id,
                                   @RequestBody ClaimRequest req) {
        return reviews.reopen(actor, id, req.expectedVersion());
    }

    public record ClaimRequest(long expectedVersion) {
    }

    public record RequestInfoRequest(long expectedVersion, String comment) {
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessRuleException("AI-4012", "非法的 " + type.getSimpleName() + "：" + raw);
        }
    }
}
