package com.campusoverflow.discovery.domain.gap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KnowledgeGapPolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    private static GapCandidate candidate(long id, int answerCount, boolean accepted, int score, Instant lastActivity,
                                         String... tags) {
        return new GapCandidate(id, 1L, "问题 " + id, answerCount, score, accepted, List.of(tags), lastActivity);
    }

    @Test
    void unansweredAndStaleQuestionReachesMediumWithoutNegatives() {
        GapCandidate question = candidate(1, 0, false, 0, NOW.minus(10, ChronoUnit.DAYS), "数据结构");

        KnowledgeGapPolicy.Assessment assessment = KnowledgeGapPolicy.assess(question, NOW, 0);

        assertThat(assessment.gapScore()).isEqualTo(55);
        assertThat(assessment.level()).isEqualTo(GapLevel.MEDIUM);
        assertThat(assessment.reasons()).containsExactly(GapReason.NO_ANSWER, GapReason.NO_ANSWER_STALE);
    }

    @Test
    void unansweredStaleWithNegativeScoreAndClusterReachesHigh() {
        GapCandidate question = candidate(1, 0, false, -3, NOW.minus(10, ChronoUnit.DAYS), "数据结构");

        KnowledgeGapPolicy.Assessment assessment = KnowledgeGapPolicy.assess(question, NOW, 7);

        assertThat(assessment.gapScore()).isEqualTo(55 + 6 + 10);
        assertThat(assessment.level()).isEqualTo(GapLevel.HIGH);
        assertThat(assessment.reasons()).containsExactly(GapReason.NO_ANSWER, GapReason.NO_ANSWER_STALE,
                GapReason.NEGATIVE_SCORE, GapReason.TAG_CLUSTER);
    }

    @Test
    void answeredButNotAcceptedIsUnsolved() {
        GapCandidate question = candidate(2, 3, false, 2, NOW.minus(2, ChronoUnit.DAYS), "算法");

        KnowledgeGapPolicy.Assessment assessment = KnowledgeGapPolicy.assess(question, NOW, 0);

        assertThat(assessment.gapScore()).isEqualTo(KnowledgeGapPolicy.UNSOLVED_POINTS);
        assertThat(assessment.level()).isEqualTo(GapLevel.LOW);
        assertThat(assessment.reasons()).containsExactly(GapReason.UNSOLVED);
    }

    @Test
    void acceptedQuestionIsNotAGapEvenWithNegativeScore() {
        GapCandidate question = candidate(3, 4, true, -8, NOW.minus(30, ChronoUnit.DAYS), "算法");

        KnowledgeGapPolicy.Assessment assessment = KnowledgeGapPolicy.assess(question, NOW, 9);

        assertThat(assessment.gapScore()).isZero();
        assertThat(assessment.reasons()).isEmpty();
    }

    @Test
    void negativeScoreBonusIsCapped() {
        GapCandidate question = candidate(4, 1, false, -50, NOW.minus(1, ChronoUnit.DAYS), "算法");

        KnowledgeGapPolicy.Assessment assessment = KnowledgeGapPolicy.assess(question, NOW, 0);

        assertThat(assessment.gapScore()).isEqualTo(KnowledgeGapPolicy.UNSOLVED_POINTS
                + KnowledgeGapPolicy.NEGATIVE_SCORE_MAX_POINTS);
    }

    @Test
    void staleBoundaryIsExclusiveAtExactThreshold() {
        GapCandidate exactlySevenDays = candidate(5, 0, false, 0, NOW.minus(7, ChronoUnit.DAYS), "算法");
        GapCandidate justOverSevenDays = candidate(6, 0, false, 0,
                NOW.minus(7, ChronoUnit.DAYS).minusSeconds(1), "算法");

        assertThat(KnowledgeGapPolicy.assess(exactlySevenDays, NOW, 0).reasons())
                .containsExactly(GapReason.NO_ANSWER);
        assertThat(KnowledgeGapPolicy.assess(justOverSevenDays, NOW, 0).reasons())
                .containsExactly(GapReason.NO_ANSWER, GapReason.NO_ANSWER_STALE);
    }

    @Test
    void rankSortsByScoreThenLongestIdleThenQuestionId() {
        GapCandidate high = candidate(1, 0, false, 0, NOW.minus(20, ChronoUnit.DAYS), "算法");
        GapCandidate sameScoreIdleLonger = candidate(3, 0, false, 0, NOW.minus(30, ChronoUnit.DAYS), "算法");
        GapCandidate low = candidate(2, 2, false, 0, NOW.minus(1, ChronoUnit.DAYS), "算法");

        List<KnowledgeGapPolicy.Assessment> ranked = KnowledgeGapPolicy.rank(
                List.of(low, high, sameScoreIdleLonger), NOW, Map.of(), 10);

        assertThat(ranked).extracting(a -> a.candidate().questionId()).containsExactly(3L, 1L, 2L);
    }

    @Test
    void rankAppliesLimitAndDropsResolvedContent() {
        GapCandidate unresolved = candidate(1, 0, false, 0, NOW.minus(2, ChronoUnit.DAYS), "算法");
        GapCandidate resolved = candidate(2, 1, true, 5, NOW.minus(2, ChronoUnit.DAYS), "算法");

        List<KnowledgeGapPolicy.Assessment> ranked = KnowledgeGapPolicy.rank(
                List.of(unresolved, resolved), NOW, Map.of(), 1);

        assertThat(ranked).hasSize(1);
        assertThat(ranked.get(0).candidate().questionId()).isEqualTo(1L);
    }

    @Test
    void unresolvedCountsAreGroupedByTag() {
        List<GapCandidate> candidates = List.of(
                candidate(1, 0, false, 0, NOW, "数据结构", "算法"),
                candidate(2, 2, false, 0, NOW, "算法"),
                candidate(3, 1, true, 3, NOW, "算法"));

        assertThat(KnowledgeGapPolicy.countUnresolvedByTag(candidates))
                .containsEntry("算法", 2)
                .containsEntry("数据结构", 1);
    }

    @Test
    void followupRejectsBlankStatusAndOverlongNote() {
        assertThatThrownBy(() -> FollowupStatus.of(" "))
                .hasMessageContaining("跟进状态不能为空");
        assertThatThrownBy(() -> FollowupStatus.of("MERGED"))
                .hasMessageContaining("HANDLED 或 IGNORED");
        assertThatThrownBy(() -> GapFollowup.mark(1, 1, FollowupStatus.HANDLED, "x".repeat(201), 9, NOW))
                .hasMessageContaining("200");
        assertThat(GapFollowup.mark(1, 1, FollowupStatus.HANDLED, "  已安排讲解  ", 9, NOW).note())
                .isEqualTo("已安排讲解");
    }
}
