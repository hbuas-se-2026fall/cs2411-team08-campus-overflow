package com.campusoverflow.discovery.interfaces;

import com.campusoverflow.discovery.application.GapFollowupView;
import com.campusoverflow.discovery.application.KnowledgeGapReport;
import com.campusoverflow.discovery.application.KnowledgeGapService;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 课程教学反馈：困惑点报告与跟进标记（仅教师/助教/管理员可见）。 */
@Tag(name = "发现 Discovery")
@RestController
@RequestMapping("/api/v1")
public class KnowledgeGapController {

    private final KnowledgeGapService gaps;

    public KnowledgeGapController(KnowledgeGapService gaps) {
        this.gaps = gaps;
    }

    @Operation(summary = "课程困惑点报告（按教学价值排序，含判定依据与共性难点标签）")
    @GetMapping("/courses/{courseId}/knowledge-gaps")
    public KnowledgeGapReport report(@Parameter(hidden = true) Optional<Actor> actor,
                                     @PathVariable long courseId,
                                     @RequestParam(required = false) Integer windowDays,
                                     @RequestParam(required = false) String level,
                                     @RequestParam(required = false) Integer limit) {
        return gaps.report(courseId, windowDays, level, limit, actor.orElse(null));
    }

    @Operation(summary = "标记困惑点跟进状态（HANDLED / IGNORED，重复提交覆盖）")
    @PostMapping("/courses/{courseId}/knowledge-gaps/{questionId}/followup")
    public GapFollowupView markFollowup(@Parameter(hidden = true) Optional<Actor> actor,
                                        @PathVariable long courseId,
                                        @PathVariable long questionId,
                                        @RequestBody FollowupRequest body) {
        return gaps.markFollowup(courseId, questionId, body.status(), body.note(), actor.orElse(null));
    }

    @Operation(summary = "撤销困惑点跟进（幂等）")
    @DeleteMapping("/courses/{courseId}/knowledge-gaps/{questionId}/followup")
    public ResponseEntity<Void> clearFollowup(@Parameter(hidden = true) Optional<Actor> actor,
                                             @PathVariable long courseId,
                                             @PathVariable long questionId) {
        gaps.clearFollowup(courseId, questionId, actor.orElse(null));
        return ResponseEntity.noContent().build();
    }

    public record FollowupRequest(String status, String note) {
    }
}
