package com.campusoverflow.reputation.interfaces;

import com.campusoverflow.reputation.application.LeaderboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理端：由账本流水重放 Redis 周/月/学期榜（B07 D6）。/api/v1/admin/** 由 hasRole("ADMIN") 守护。 */
@Tag(name = "排行榜 Leaderboard")
@RestController
@RequestMapping("/api/v1/admin/leaderboard")
public class LeaderboardAdminController {

    private final LeaderboardService leaderboard;

    public LeaderboardAdminController(LeaderboardService leaderboard) {
        this.leaderboard = leaderboard;
    }

    @Operation(summary = "重建周期榜单（从声誉账本流水重放周/月/学期榜，幂等）")
    @PostMapping("/rebuild")
    public Map<String, Integer> rebuild() {
        return leaderboard.rebuild();
    }
}
