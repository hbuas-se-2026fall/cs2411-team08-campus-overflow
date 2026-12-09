package com.campusoverflow.discovery.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** B13：候选处置状态机（PENDING → DISMISSED / MERGED，终态不回退且幂等）。 */
class DuplicateCandidateTest {

    private static final Instant NOW = Instant.parse("2026-12-10T02:00:00Z");
    private static final Instant LATER = NOW.plusSeconds(3600);

    private DuplicateCandidate pending() {
        return DuplicateCandidate.detect(1L, 12L, 18L, 0.82, List.of("算法"), NOW);
    }

    @Test
    @DisplayName("PENDING → MERGED，记录处置人与时间")
    void pendingBecomesMerged() {
        DuplicateCandidate merged = pending().markMerged(7L, NOW);

        assertThat(merged.status()).isEqualTo(DuplicateStatus.MERGED);
        assertThat(merged.merged()).isTrue();
        assertThat(merged.pending()).isFalse();
        assertThat(merged.handledBy()).isEqualTo(7L);
        assertThat(merged.handledAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("已合并再合并是幂等的：保留首次处置人与时间")
    void mergedStaysMerged() {
        DuplicateCandidate merged = pending().markMerged(7L, NOW).markMerged(9L, LATER);

        assertThat(merged.status()).isEqualTo(DuplicateStatus.MERGED);
        assertThat(merged.handledBy()).isEqualTo(7L);
        assertThat(merged.handledAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("已忽略的候选不能合并：409 DIS-1012")
    void dismissedCannotBeMerged() {
        DuplicateCandidate dismissed = pending().dismiss(7L, NOW);

        assertThatThrownBy(() -> dismissed.markMerged(7L, LATER))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("已被忽略");
    }

    @Test
    @DisplayName("已合并的候选不能再被忽略：409 DIS-1012")
    void mergedCannotBeDismissed() {
        DuplicateCandidate merged = pending().markMerged(7L, NOW);

        assertThatThrownBy(() -> merged.dismiss(9L, LATER))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("已完成合并");
    }

    @Test
    @DisplayName("状态解析接受 MERGED，非法值给出三种可选")
    void statusParsingAcceptsMerged() {
        assertThat(DuplicateStatus.of(" merged ")).isEqualTo(DuplicateStatus.MERGED);
        assertThatThrownBy(() -> DuplicateStatus.of("FOO"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("PENDING、DISMISSED 或 MERGED");
    }
}
