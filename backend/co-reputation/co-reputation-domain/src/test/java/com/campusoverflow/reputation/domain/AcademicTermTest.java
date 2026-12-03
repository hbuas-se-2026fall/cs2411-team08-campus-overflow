package com.campusoverflow.reputation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** B07：排行榜时间窗起点（校园时区 Asia/Shanghai）。 */
class AcademicTermTest {

    private static final ZoneId CAMPUS = AcademicTerm.CAMPUS_ZONE;

    @Test
    void weekStartIsMondayMidnightCampusTime() {
        // 2026-10-08 是周四；其所在 ISO 周的周一是 2026-10-05
        Instant at = LocalDate.of(2026, 10, 8).atTime(10, 0).atZone(CAMPUS).toInstant();

        Instant start = AcademicTerm.weekStart(at);

        assertThat(start.atZone(CAMPUS).toLocalDate()).isEqualTo(LocalDate.of(2026, 10, 5));
        assertThat(start.atZone(CAMPUS).toLocalTime().toString()).isEqualTo("00:00");
        assertThat(AcademicTerm.weekKey(at)).isEqualTo("2026-W41");
    }

    @Test
    void monthStartIsFirstDayMidnight() {
        Instant at = LocalDate.of(2026, 10, 8).atTime(10, 0).atZone(CAMPUS).toInstant();

        Instant start = AcademicTerm.monthStart(at);

        assertThat(start.atZone(CAMPUS).toLocalDate()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(AcademicTerm.monthKey(at)).isEqualTo("2026-10");
    }

    @Test
    void termStartFollowsCampusCalendar() {
        Instant fallDate = LocalDate.of(2026, 10, 8).atTime(10, 0).atZone(CAMPUS).toInstant();
        Instant springDate = LocalDate.of(2026, 4, 20).atTime(10, 0).atZone(CAMPUS).toInstant();
        Instant januaryDate = LocalDate.of(2027, 1, 10).atTime(10, 0).atZone(CAMPUS).toInstant();

        assertThat(AcademicTerm.termKey(fallDate)).isEqualTo("2026-FALL");
        assertThat(AcademicTerm.termStart(fallDate).atZone(CAMPUS).toLocalDate())
                .isEqualTo(LocalDate.of(2026, 8, 1));

        assertThat(AcademicTerm.termKey(springDate)).isEqualTo("2026-SPRING");
        assertThat(AcademicTerm.termStart(springDate).atZone(CAMPUS).toLocalDate())
                .isEqualTo(LocalDate.of(2026, 2, 1));

        // 1 月属于跨年秋季学期，学期起点是上一年 8 月 1 日
        assertThat(AcademicTerm.termKey(januaryDate)).isEqualTo("2026-FALL");
        assertThat(AcademicTerm.termStart(januaryDate).atZone(CAMPUS).toLocalDate())
                .isEqualTo(LocalDate.of(2026, 8, 1));
    }
}
