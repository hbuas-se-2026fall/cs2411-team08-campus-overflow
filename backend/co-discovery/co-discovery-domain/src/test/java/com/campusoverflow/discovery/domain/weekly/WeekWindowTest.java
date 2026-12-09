package com.campusoverflow.discovery.domain.weekly;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class WeekWindowTest {

    @Test
    void parsesIsoWeekLabel() {
        WeekWindow window = WeekWindow.parse("2026-W49");

        assertThat(window.start()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(window.endInclusive()).isEqualTo(LocalDate.of(2026, 12, 6));
        assertThat(window.endExclusive()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(window.label()).isEqualTo("2026-W49");
    }

    @Test
    void acceptsLowercaseAndSingleDigitWeek() {
        assertThat(WeekWindow.parse(" 2026-w9 ").label()).isEqualTo("2026-W09");
    }

    @Test
    void rejectsMalformedLabels() {
        assertThatThrownBy(() -> WeekWindow.parse(null))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("不能为空");
        assertThatThrownBy(() -> WeekWindow.parse("2026-49"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("格式");
        assertThatThrownBy(() -> WeekWindow.parse("2026-W00"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("W01");
        assertThatThrownBy(() -> WeekWindow.parse("2026-W54"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("W01");
    }

    @Test
    void rejectsWeekThatDoesNotExistInThatYear() {
        // 2025 年只有 52 个 ISO 周，W53 会被算到 2026 年第 1 周，必须挡住避免周次错位
        assertThatThrownBy(() -> WeekWindow.parse("2025-W53"))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("不存在第 53 周");
    }

    @Test
    void latestCompleteSkipsTheRunningWeek() {
        Instant wednesday = Instant.parse("2026-12-09T08:00:00Z");

        assertThat(WeekWindow.latestComplete(wednesday).label()).isEqualTo("2026-W49");
        assertThat(WeekWindow.latestComplete(wednesday).start()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void latestCompleteOnMondayPointsToPreviousWeek() {
        Instant monday = Instant.parse("2026-12-07T00:00:00Z");

        assertThat(WeekWindow.latestComplete(monday).label()).isEqualTo("2026-W49");
    }

    @Test
    void instantBoundariesAreMondayToMondayUtc() {
        WeekWindow window = WeekWindow.parse("2026-W49");

        assertThat(window.from()).isEqualTo(Instant.parse("2026-11-30T00:00:00Z"));
        assertThat(window.to()).isEqualTo(Instant.parse("2026-12-07T00:00:00Z"));
        assertThat(window.contains(Instant.parse("2026-11-30T00:00:00Z"))).isTrue();
        assertThat(window.contains(Instant.parse("2026-12-06T23:59:59Z"))).isTrue();
        assertThat(window.contains(Instant.parse("2026-12-07T00:00:00Z"))).isFalse();
        assertThat(window.contains(null)).isFalse();
    }

    @Test
    void ofStartRequiresMonday() {
        assertThatThrownBy(() -> WeekWindow.ofStart(LocalDate.of(2026, 12, 1)))
                .isInstanceOf(BusinessRuleException.class).hasMessageContaining("周一");
        assertThat(WeekWindow.ofStart(LocalDate.of(2026, 11, 30)).label()).isEqualTo("2026-W49");
    }

    @Test
    void previousMovesOneWeekBack() {
        assertThat(WeekWindow.parse("2026-W49").previous().label()).isEqualTo("2026-W48");
        assertThat(WeekWindow.parse("2026-W01").previous().label()).isEqualTo("2025-W52");
    }
}
