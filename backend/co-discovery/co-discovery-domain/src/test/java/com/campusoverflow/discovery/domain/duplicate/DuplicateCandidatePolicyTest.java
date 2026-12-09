package com.campusoverflow.discovery.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class DuplicateCandidatePolicyTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");

    @Test
    void identicalTitlesAreCompletelySimilar() {
        assertThat(DuplicateCandidatePolicy.titleSimilarity("红黑树删除", "红黑树删除")).isEqualTo(1.0);
    }

    @Test
    void nearIdenticalChineseTitlesScoreHigh() {
        assertThat(DuplicateCandidatePolicy.titleSimilarity("红黑树的删除操作", "红黑树删除操作"))
                .isEqualTo(0.625);
        assertThat(DuplicateCandidatePolicy.titleSimilarity("红黑树", "红黑树删除")).isEqualTo(0.5);
    }

    @Test
    void punctuationSpacingAndCaseAreNormalized() {
        assertThat(DuplicateCandidatePolicy.titleSimilarity("红黑树（删除）", "红黑树删除")).isEqualTo(1.0);
        assertThat(DuplicateCandidatePolicy.titleSimilarity("Binary Search Tree", "binary  search tree"))
                .isEqualTo(1.0);
    }

    @Test
    void unrelatedTitlesStayBelowThreshold() {
        assertThat(DuplicateCandidatePolicy.titleSimilarity("红黑树删除", "数据结构线性表")).isZero();
        assertThat(DuplicateCandidatePolicy.titleSimilarity("红黑树删除", null)).isZero();
    }

    @Test
    void detectKeepsCanonicalPairOrderAndSortsBySimilarity() {
        List<QuestionProfile> profiles = List.of(
                profile(4, "红黑树删除", "红黑树"),
                profile(1, "红黑树的删除操作", "算法", "数据结构"),
                profile(3, "数据结构线性表", "数据结构"),
                profile(2, "红黑树删除操作", "算法"));

        List<DuplicateCandidatePolicy.Match> matches = DuplicateCandidatePolicy.detect(profiles, 0.5, 10);

        assertThat(matches).extracting(DuplicateCandidatePolicy.Match::sourceQuestionId)
                .containsExactly(2L, 1L);
        assertThat(matches).extracting(DuplicateCandidatePolicy.Match::targetQuestionId)
                .containsExactly(4L, 2L);
        assertThat(matches).extracting(DuplicateCandidatePolicy.Match::similarity)
                .containsExactly(0.6667, 0.625);
        assertThat(matches.get(0).sharedTags()).isEmpty();
        assertThat(matches.get(1).sharedTags()).containsExactly("算法");
    }

    @Test
    void limitTruncatesAfterSorting() {
        List<QuestionProfile> profiles = List.of(
                profile(1, "红黑树的删除操作", "算法"),
                profile(2, "红黑树删除操作", "算法"),
                profile(4, "红黑树删除", "算法"));

        assertThat(DuplicateCandidatePolicy.detect(profiles, 0.5, 1))
                .extracting(DuplicateCandidatePolicy.Match::sourceQuestionId)
                .containsExactly(2L);
    }

    @Test
    void higherThresholdFiltersWeakPairs() {
        List<QuestionProfile> profiles = List.of(
                profile(1, "红黑树的删除操作", "算法"),
                profile(2, "红黑树删除操作", "算法"),
                profile(4, "红黑树删除", "算法"));

        assertThat(DuplicateCandidatePolicy.detect(profiles, 0.65, 10)).hasSize(1);
    }

    @Test
    void sharedTagsAreDistinctAndSorted() {
        assertThat(DuplicateCandidatePolicy.sharedTags(List.of("算法", "数据结构", "算法"), List.of("数据结构")))
                .containsExactly("数据结构");
    }

    @Test
    void invalidThresholdIsRejected() {
        assertThatThrownBy(() -> DuplicateCandidatePolicy.detect(List.of(), 0, 10))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("0–1");
        assertThatThrownBy(() -> DuplicateCandidatePolicy.detect(List.of(), 1.5, 10))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("0–1");
    }

    private static QuestionProfile profile(long id, String title, String... tags) {
        return new QuestionProfile(id, title, List.of(tags), 0, false, NOW);
    }
}
