package com.campusoverflow.discovery.interfaces;

import com.campusoverflow.discovery.application.WeeklyReportService;
import com.campusoverflow.discovery.application.WeeklyReportView;
import com.campusoverflow.shared.security.Actor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Optional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 课程教学周报（仅教师/助教/管理员可见）；按需生成，同课程同周幂等。 */
@Tag(name = "发现 Discovery")
@RestController
@RequestMapping("/api/v1")
public class WeeklyReportController {

    private final WeeklyReportService reports;

    public WeeklyReportController(WeeklyReportService reports) {
        this.reports = reports;
    }

    @Operation(summary = "最近一个完整周的课程周报（不存在则按需生成并固化）")
    @GetMapping("/courses/{courseId}/weekly-reports/latest")
    public WeeklyReportView latest(@Parameter(hidden = true) Optional<Actor> actor,
                                   @PathVariable long courseId) {
        return reports.latest(courseId, actor.orElse(null));
    }

    @Operation(summary = "指定 ISO 周的课程周报，week 形如 2026-W49")
    @GetMapping("/courses/{courseId}/weekly-reports")
    public WeeklyReportView byWeek(@Parameter(hidden = true) Optional<Actor> actor,
                                   @PathVariable long courseId,
                                   @RequestParam String week) {
        return reports.byWeek(courseId, week, actor.orElse(null));
    }
}
