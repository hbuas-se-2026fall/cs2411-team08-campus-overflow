package com.campusoverflow.reputation.application;

import com.campusoverflow.identity.api.IdentityApi;
import com.campusoverflow.identity.api.UserSummary;
import com.campusoverflow.reputation.api.event.ReputationChangedEvent;
import com.campusoverflow.reputation.domain.AcademicTerm;
import com.campusoverflow.reputation.domain.CourseContributionRepository;
import com.campusoverflow.reputation.domain.LedgerEntry;
import com.campusoverflow.reputation.domain.LedgerRepository;
import com.campusoverflow.reputation.domain.ReputationAccount;
import com.campusoverflow.reputation.domain.ReputationAccountRepository;
import com.campusoverflow.shared.event.ProcessedEventStore;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 排行榜：周/月/学期榜来自 Redis ZSET，总榜直接读账户表；课程榜读课程贡献流水（B07）。
 * 榜单可由账本重建：管理员接口按 rep_ledger 的 REPUTATION 币种流水重放 Redis 榜。
 */
@Service
public class LeaderboardService {

    private final LeaderboardStore store;
    private final ReputationAccountRepository accounts;
    private final IdentityApi identity;
    private final CourseContributionRepository contributions;
    private final LedgerRepository ledger;
    private final ProcessedEventStore processed;
    private final Clock clock;

    @Autowired
    public LeaderboardService(LeaderboardStore store, ReputationAccountRepository accounts, IdentityApi identity,
                              CourseContributionRepository contributions, LedgerRepository ledger,
                              ProcessedEventStore processed, Clock clock) {
        this.store = store;
        this.accounts = accounts;
        this.identity = identity;
        this.contributions = contributions;
        this.ledger = ledger;
        this.processed = processed;
        this.clock = clock;
    }

    /** 兼容既有单元测试：不启用课程榜与重建。 */
    public LeaderboardService(LeaderboardStore store, ReputationAccountRepository accounts, IdentityApi identity,
                              ProcessedEventStore processed, Clock clock) {
        this(store, accounts, identity, null, null, processed, clock);
    }

    private static final String CONSUMER = "reputation.leaderboard";

    @EventListener
    @Transactional
    public void on(ReputationChangedEvent e) {
        if (!processed.markProcessed(e.eventId(), CONSUMER)) {
            return;
        }
        if (e.delta() != 0) {
            store.increment(e.userId(), e.delta(), e.occurredAt());
        }
    }

    public List<LeaderboardEntryView> top(LeaderboardPeriod period, int limit) {
        return top(period, limit, null, null, null);
    }

    /** B07：courseId 提供则走课程贡献榜（仅课程成员/管理员可查）；role 可选过滤。默认（都不传）保持全局行为。 */
    @Transactional(readOnly = true)
    public List<LeaderboardEntryView> top(LeaderboardPeriod period, int limit, Long courseId, Role role,
                                          Actor actor) {
        if (courseId != null) {
            ensureCourseViewer(actor, courseId);
            return courseTop(period, limit, courseId, role);
        }
        List<LeaderboardStore.Entry> entries = globalTopRaw(period, limit);
        return role == null ? decorate(entries) : filterByRole(entries, role);
    }

    private void ensureCourseViewer(Actor actor, Long courseId) {
        if (actor == null) {
            throw new ForbiddenException("REP-5007", "请先登录后查看课程排行榜");
        }
        if (!actor.isAdmin() && !identity.isCourseMember(actor.userId(), courseId)) {
            throw new ForbiddenException("REP-5007", "仅课程成员可查看课程排行榜");
        }
    }

    private List<LeaderboardStore.Entry> globalTopRaw(LeaderboardPeriod period, int fetch) {
        if (period == LeaderboardPeriod.ALL) {
            return accounts.topByReputation(fetch).stream()
                    .map(a -> new LeaderboardStore.Entry(a.userId(), a.reputation())).toList();
        }
        return store.top(period, clock.instant(), fetch);
    }

    private List<LeaderboardEntryView> filterByRole(List<LeaderboardStore.Entry> entries, Role role) {
        Map<Long, UserSummary> users = identity.findUsers(entries.stream()
                .map(LeaderboardStore.Entry::userId).toList());
        List<LeaderboardEntryView> view = new ArrayList<>();
        int rank = 1;
        for (LeaderboardStore.Entry entry : entries) {
            UserSummary user = users.get(entry.userId());
            if (user == null || user.role() != role) {
                continue;
            }
            view.add(new LeaderboardEntryView(rank++, entry.userId(), user.displayName(), user.verified(),
                    entry.score()));
        }
        return view;
    }

    private List<LeaderboardEntryView> decorate(List<LeaderboardStore.Entry> entries) {
        Map<Long, UserSummary> users = identity.findUsers(entries.stream()
                .map(LeaderboardStore.Entry::userId).toList());
        List<LeaderboardEntryView> view = new ArrayList<>();
        int rank = 1;
        for (LeaderboardStore.Entry entry : entries) {
            UserSummary user = users.get(entry.userId());
            view.add(new LeaderboardEntryView(rank++, entry.userId(), displayName(user), verified(user),
                    entry.score()));
        }
        return view;
    }

    /** 课程贡献榜：rep_course_contribution 按时间窗 SUM，天然可由流水重建。 */
    private List<LeaderboardEntryView> courseTop(LeaderboardPeriod period, int limit, Long courseId, Role role) {
        Instant from = windowStart(period);
        List<CourseContributionRepository.CourseRank> ranks = contributions.topByCourse(courseId, from, null, limit);
        Map<Long, UserSummary> users = identity.findUsers(ranks.stream()
                .map(CourseContributionRepository.CourseRank::userId).toList());
        List<LeaderboardEntryView> view = new ArrayList<>();
        int rank = 1;
        for (CourseContributionRepository.CourseRank r : ranks) {
            UserSummary user = users.get(r.userId());
            if (role != null && (user == null || user.role() != role)) {
                continue;
            }
            view.add(new LeaderboardEntryView(rank++, r.userId(), displayName(user), verified(user), r.delta()));
        }
        return view;
    }

    private Instant windowStart(LeaderboardPeriod period) {
        Instant now = clock.instant();
        return switch (period) {
            case WEEK -> AcademicTerm.weekStart(now);
            case MONTH -> AcademicTerm.monthStart(now);
            case TERM -> AcademicTerm.termStart(now);
            case ALL -> null;
        };
    }

    /**
     * 榜单重建（D6）：从 rep_ledger REPUTATION 币种流水按时间窗重放周/月/学期榜。
     * 幂等：每个 key 先 DEL 再全量写入。总榜读账户表无需重建；课程榜由贡献流水直接聚合。
     *
     * @return 各周期重建的榜单 key 数
     */
    @Transactional(readOnly = true)
    public Map<String, Integer> rebuild() {
        List<LedgerEntry> entries = ledger.findReputationEntries();
        Map<String, Map<Long, Long>> weekly = new LinkedHashMap<>();
        Map<String, Map<Long, Long>> monthly = new LinkedHashMap<>();
        Map<String, Map<Long, Long>> termly = new LinkedHashMap<>();
        for (LedgerEntry entry : entries) {
            Instant at = entry.createdAt();
            weekly.computeIfAbsent(AcademicTerm.weekKey(at), k -> new HashMap<>())
                    .merge(entry.userId(), (long) entry.delta(), Long::sum);
            monthly.computeIfAbsent(AcademicTerm.monthKey(at), k -> new HashMap<>())
                    .merge(entry.userId(), (long) entry.delta(), Long::sum);
            termly.computeIfAbsent(AcademicTerm.termKey(at), k -> new HashMap<>())
                    .merge(entry.userId(), (long) entry.delta(), Long::sum);
        }
        weekly.forEach((key, scores) -> store.replace(LeaderboardPeriod.WEEK, key, scores));
        monthly.forEach((key, scores) -> store.replace(LeaderboardPeriod.MONTH, key, scores));
        termly.forEach((key, scores) -> store.replace(LeaderboardPeriod.TERM, key, scores));
        return Map.of("week", weekly.size(), "month", monthly.size(), "term", termly.size());
    }

    private static String displayName(UserSummary user) {
        return user == null ? "未知用户" : user.displayName();
    }

    private static boolean verified(UserSummary user) {
        return user != null && user.verified();
    }
}
