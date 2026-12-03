package com.campusoverflow.reputation.interfaces;

import com.campusoverflow.reputation.application.LeaderboardEntryView;
import com.campusoverflow.reputation.application.LeaderboardPeriod;
import com.campusoverflow.reputation.application.LeaderboardService;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "排行榜 Leaderboard")
@RestController
@RequestMapping("/api/v1/leaderboard")
public class LeaderboardController {

    private final LeaderboardService leaderboard;

    public LeaderboardController(LeaderboardService leaderboard) {
        this.leaderboard = leaderboard;
    }

    /**
     * B07：courseId 提供则返回课程贡献榜（应用层校验课程成员资格）；role 可选按全局角色过滤；
     * period 承载时间范围（week=ISO 周 / month=自然月 / term=学期 / all）。不传保持全局行为。
     */
    @Operation(summary = "排行榜（period: week/month/term/all；courseId=课程贡献榜；role=角色过滤）")
    @GetMapping
    public List<LeaderboardEntryView> top(@Parameter(hidden = true) Actor actor,
                                          @RequestParam(defaultValue = "week") String period,
                                          @RequestParam(required = false) Long courseId,
                                          @RequestParam(required = false) String role,
                                          @RequestParam(defaultValue = "20") int limit) {
        Role roleFilter = role == null || role.isBlank() ? null : Role.valueOf(role.toUpperCase(Locale.ROOT));
        return leaderboard.top(LeaderboardPeriod.valueOf(period.toUpperCase(Locale.ROOT)), limit, courseId,
                roleFilter, actor);
    }
}
