package com.campusoverflow.reputation.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.qa.api.event.AnswerAcceptedEvent;
import com.campusoverflow.qa.api.event.AnswerEndorsementRevokedEvent;
import com.campusoverflow.qa.api.event.AnswerUnacceptedEvent;
import com.campusoverflow.qa.api.event.VoteCastEvent;
import com.campusoverflow.reputation.application.fake.ReputationFixtures;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryAccounts;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryBadges;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryBounties;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryContributions;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryLeaderboard;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryLedger;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.InMemoryProcessed;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.RecordingAudit;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.RecordingEvents;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.StubIdentity;
import com.campusoverflow.reputation.application.fake.ReputationFixtures.StubQa;
import com.campusoverflow.reputation.domain.AcademicTerm;
import com.campusoverflow.reputation.domain.CourseContribution;
import com.campusoverflow.reputation.domain.LedgerEntry;
import com.campusoverflow.reputation.domain.ReputationAccount;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** B07：课程贡献流水、课程/角色排行榜、榜单重建。 */
class ReputationB07Test {

    private static final java.time.Instant NOW = ReputationFixtures.NOW;

    private final InMemoryAccounts accounts = new InMemoryAccounts();
    private final InMemoryLedger ledger = new InMemoryLedger();
    private final InMemoryBadges badges = new InMemoryBadges();
    private final RecordingEvents events = new RecordingEvents();
    private final StubIdentity identity = new StubIdentity();
    private final StubQa qa = new StubQa();
    private final RecordingAudit audit = new RecordingAudit();
    private final InMemoryContributions contributions = new InMemoryContributions();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private final BadgeService badgeService = new BadgeService(badges, events, clock);
    private final ReputationLedgerService ledgerService = new ReputationLedgerService(accounts, ledger, badgeService,
            events, clock);
    private final BountyService bountyService = new BountyService(new InMemoryBounties(), accounts, ledgerService, qa,
            identity, events, audit, clock);
    private final ReputationEventHandlers handlers = new ReputationEventHandlers(accounts, ledger, ledgerService,
            badgeService, bountyService, clock, (userId, amount, eventId) -> { }, qa, contributions);

    @Test
    void acceptedAnswerInCourseWritesPositiveContribution() {
        accounts.save(ReputationAccount.open(2, 0));
        qa.question(10, 99L, 1L, null, false);

        handlers.on(new AnswerAcceptedEvent("e1", NOW, 50, 10, 2, 1, 1, "标题"));

        assertThat(contributions.items).hasSize(1);
        CourseContribution c = contributions.items.get(0);
        assertThat(c.userId()).isEqualTo(2L);
        assertThat(c.courseId()).isEqualTo(1L);
        assertThat(c.reason()).isEqualTo(com.campusoverflow.reputation.domain.ReputationReason.ANSWER_ACCEPTED);
        assertThat(c.delta()).isEqualTo(15);
        assertThat(c.eventId()).isEqualTo("e1");
    }

    @Test
    void questionWithoutCourseWritesNoContribution() {
        accounts.save(ReputationAccount.open(2, 0));
        qa.question(10, 99L, null, null, false); // 无课程归属

        handlers.on(new AnswerAcceptedEvent("e1", NOW, 50, 10, 2, 1, 1, "标题"));

        assertThat(accounts.get(2).reputation()).isEqualTo(15);
        assertThat(contributions.items).isEmpty();
    }

    @Test
    void duplicateEventWritesNoSecondContribution() {
        accounts.save(ReputationAccount.open(2, 0));
        qa.question(10, 99L, 1L, null, false);
        AnswerAcceptedEvent event = new AnswerAcceptedEvent("e1", NOW, 50, 10, 2, 1, 1, "标题");

        handlers.on(event);
        handlers.on(event);

        assertThat(contributions.items).hasSize(1);
    }

    @Test
    void unacceptedAnswerWritesReversalContribution() {
        accounts.save(ReputationAccount.open(2, 0));
        qa.question(10, 99L, 1L, null, false);
        handlers.on(new AnswerAcceptedEvent("e1", NOW, 50, 10, 2, 1, 1, "标题"));

        handlers.on(new AnswerUnacceptedEvent("e2", NOW, 50, 10, 2, 1, 1, "标题"));

        assertThat(accounts.get(2).reputation()).isZero();
        assertThat(contributions.items).hasSize(2);
        assertThat(contributions.items.get(1).delta()).isEqualTo(-15);
        assertThat(contributions.items.get(1).eventId()).isEqualTo("e2");
    }

    @Test
    void questionVoteWritesContributionForTargetAuthor() {
        accounts.save(ReputationAccount.open(3, 0));
        qa.question(10, 99L, 1L, null, false);

        handlers.on(new VoteCastEvent("v1", NOW, "QUESTION", 10, 3, 4, 10, 0, 1));

        assertThat(contributions.items).hasSize(1);
        assertThat(contributions.items.get(0).userId()).isEqualTo(3L);
        assertThat(contributions.items.get(0).delta()).isPositive();
    }

    @Test
    void endorsementRevocationWritesNegativeContribution() {
        accounts.save(ReputationAccount.open(2, 0));
        qa.question(10, 99L, 1L, null, false);
        handlers.on(new com.campusoverflow.qa.api.event.AnswerEndorsedEvent("e1", NOW, 50, 10, 2, 1, "标题"));

        handlers.on(new AnswerEndorsementRevokedEvent("e2", NOW, 50, 10, 2, 1, "MANUAL", 1));

        assertThat(contributions.items).hasSize(2);
        assertThat(contributions.items.get(1).delta()).isEqualTo(-5);
    }

    @Test
    void courseLeaderboardSumsContributionsInWindow() {
        qa.question(10, 99L, 1L, null, false);
        contributions.append(CourseContribution.of(2, 1L, "e1",
                com.campusoverflow.reputation.domain.ReputationReason.ANSWER_ACCEPTED, 15, NOW));
        contributions.append(CourseContribution.of(3, 1L, "e2",
                com.campusoverflow.reputation.domain.ReputationReason.QUESTION_VOTE, 2, NOW));
        contributions.append(CourseContribution.of(2, 1L, "e3",
                com.campusoverflow.reputation.domain.ReputationReason.ANSWER_ACCEPTED, -15, NOW));
        identity.user(3, "小明", Role.STUDENT).user(2, "小红", Role.STUDENT);

        LeaderboardService leaderboard = new LeaderboardService(new InMemoryLeaderboard(), accounts, identity,
                contributions, ledger, new InMemoryProcessed(), clock);

        List<LeaderboardEntryView> week = leaderboard.top(
                LeaderboardPeriod.WEEK, 10, 1L, null, new Actor(2, "小红", Role.STUDENT));
        List<LeaderboardEntryView> all = leaderboard.top(
                LeaderboardPeriod.ALL, 10, 1L, null, new Actor(2, "小红", Role.STUDENT));

        assertThat(week).hasSize(2);
        assertThat(week.get(0).userId()).isEqualTo(3L);
        assertThat(week.get(0).score()).isEqualTo(2);
        assertThat(all).hasSize(2);
        assertThat(all.get(0).userId()).isEqualTo(3L);
        assertThat(all.get(0).score()).isEqualTo(2);
    }

    @Test
    void courseLeaderboardRejectsOutsiders() {
        qa.question(10, 99L, 1L, null, false);
        identity.nonMember(3);
        LeaderboardService leaderboard = new LeaderboardService(new InMemoryLeaderboard(), accounts, identity,
                contributions, ledger, new InMemoryProcessed(), clock);

        assertThatThrownBy(() -> leaderboard.top(LeaderboardPeriod.WEEK, 10, 1L, null,
                new Actor(3, "外人", Role.STUDENT)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> leaderboard.top(LeaderboardPeriod.WEEK, 10, 1L, null, null))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void rebuildReplaysLedgerIntoPeriodKeys() {
        accounts.save(ReputationAccount.open(2, 0));
        qa.question(10, 99L, 1L, null, false);
        handlers.on(new AnswerAcceptedEvent("e1", NOW, 50, 10, 2, 1, 1, "标题"));

        InMemoryLeaderboard store = new InMemoryLeaderboard();
        LeaderboardService leaderboard = new LeaderboardService(store, accounts, identity, contributions, ledger,
                new InMemoryProcessed(), clock);
        var counts = leaderboard.rebuild();

        assertThat(store.replaced.keySet()).containsExactlyInAnyOrder(
                "week:" + AcademicTerm.weekKey(NOW),
                "month:" + AcademicTerm.monthKey(NOW),
                "term:" + AcademicTerm.termKey(NOW));
        assertThat(store.replaced.get("week:" + AcademicTerm.weekKey(NOW))).containsEntry(2L, 15L);
        assertThat(counts).containsEntry("week", 1).containsEntry("month", 1).containsEntry("term", 1);
    }

    @Test
    void roleFilterKeepsOnlyMatchingRole() {
        identity.user(1, "王老师", Role.TEACHER).user(2, "小红", Role.STUDENT);
        InMemoryLeaderboard store = new InMemoryLeaderboard() {
            @Override
            public List<Entry> top(LeaderboardPeriod period, java.time.Instant at, int limit) {
                return List.of(new Entry(1L, 40), new Entry(2L, 30));
            }
        };
        LeaderboardService leaderboard = new LeaderboardService(store, accounts, identity, contributions, ledger,
                new InMemoryProcessed(), clock);

        List<LeaderboardEntryView> teachers = leaderboard.top(LeaderboardPeriod.WEEK, 10, null, Role.TEACHER, null);
        List<LeaderboardEntryView> students = leaderboard.top(LeaderboardPeriod.WEEK, 10, null, Role.STUDENT, null);

        assertThat(teachers).extracting(LeaderboardEntryView::userId).containsExactly(1L);
        assertThat(students).extracting(LeaderboardEntryView::userId).containsExactly(2L);
    }

    @Test
    void globalTopWithoutParamsKeepsLegacyBehavior() {
        identity.user(1, "王老师", Role.TEACHER);
        InMemoryLeaderboard store = new InMemoryLeaderboard();
        LeaderboardService leaderboard = new LeaderboardService(store, accounts, identity, contributions, ledger,
                new InMemoryProcessed(), clock);

        List<LeaderboardEntryView> entries = leaderboard.top(LeaderboardPeriod.WEEK, 10);

        assertThat(entries).extracting(LeaderboardEntryView::userId).containsExactly(1L);
        assertThat(entries.get(0).score()).isEqualTo(42);
        assertThat(entries.get(0).rank()).isEqualTo(1);
    }
}
