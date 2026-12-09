package com.campusoverflow.discovery.interfaces;

import com.campusoverflow.discovery.application.DuplicateCandidateService;
import com.campusoverflow.discovery.application.DuplicateCandidateView;
import com.campusoverflow.discovery.application.DuplicateScanView;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 重复问题候选的扫描、列表与忽略（仅教师/助教/管理员可见）。 */
@Tag(name = "发现 Discovery")
@RestController
@RequestMapping("/api/v1")
public class DuplicateCandidateController {

    private final DuplicateCandidateService duplicates;

    public DuplicateCandidateController(DuplicateCandidateService duplicates) {
        this.duplicates = duplicates;
    }

    @Operation(summary = "扫描课程内重复问题候选（标题相似度，按窗口内活跃问题）")
    @PostMapping("/courses/{courseId}/duplicate-candidates/scan")
    public DuplicateScanView scan(@Parameter(hidden = true) Optional<Actor> actor,
                                  @PathVariable long courseId,
                                  @RequestParam(required = false) Integer windowDays,
                                  @RequestParam(required = false) Integer limit) {
        return duplicates.scan(courseId, windowDays, limit, actor.orElse(null));
    }

    @Operation(summary = "重复问题候选列表（默认只看 PENDING）")
    @GetMapping("/courses/{courseId}/duplicate-candidates")
    public List<DuplicateCandidateView> list(@Parameter(hidden = true) Optional<Actor> actor,
                                             @PathVariable long courseId,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) Integer limit) {
        return duplicates.list(courseId, status, limit, actor.orElse(null));
    }

    @Operation(summary = "忽略重复候选（幂等）")
    @PostMapping("/courses/{courseId}/duplicate-candidates/{candidateId}/dismiss")
    public ResponseEntity<Void> dismiss(@Parameter(hidden = true) Optional<Actor> actor,
                                        @PathVariable long courseId,
                                        @PathVariable long candidateId) {
        duplicates.dismiss(courseId, candidateId, actor.orElse(null));
        return ResponseEntity.noContent().build();
    }
}
