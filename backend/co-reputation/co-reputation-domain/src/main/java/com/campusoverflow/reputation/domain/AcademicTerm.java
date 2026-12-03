package com.campusoverflow.reputation.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;

/**
 * 排行榜周期键。学期划分（可按学校校历调整）：2–7 月为春季学期，8–12 月与次年 1 月为秋季学期。
 */
public final class AcademicTerm {

    public static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Shanghai");

    private AcademicTerm() {
    }

    public static String termKey(Instant at) {
        LocalDate date = at.atZone(CAMPUS_ZONE).toLocalDate();
        int month = date.getMonthValue();
        int year = date.getYear();
        if (month >= 2 && month <= 7) {
            return year + "-SPRING";
        }
        return (month == 1 ? year - 1 : year) + "-FALL";
    }

    public static String weekKey(Instant at) {
        LocalDate date = at.atZone(CAMPUS_ZONE).toLocalDate();
        int weekYear = date.get(IsoFields.WEEK_BASED_YEAR);
        int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return String.format("%d-W%02d", weekYear, week);
    }

    public static String monthKey(Instant at) {
        LocalDate date = at.atZone(CAMPUS_ZONE).toLocalDate();
        return String.format("%d-%02d", date.getYear(), date.getMonthValue());
    }

    /** 周榜窗口起点：所在 ISO 周的周一 00:00（校园时区）。 */
    public static Instant weekStart(Instant at) {
        LocalDate date = at.atZone(CAMPUS_ZONE).toLocalDate();
        LocalDate monday = date.with(java.time.DayOfWeek.MONDAY);
        return monday.atStartOfDay(CAMPUS_ZONE).toInstant();
    }

    /** 月榜窗口起点：所在自然月 1 日 00:00（校园时区）。 */
    public static Instant monthStart(Instant at) {
        LocalDate date = at.atZone(CAMPUS_ZONE).toLocalDate().withDayOfMonth(1);
        return date.atStartOfDay(CAMPUS_ZONE).toInstant();
    }

    /** 学期榜窗口起点：秋季学期 8 月 1 日、春季学期 2 月 1 日 00:00（校园时区）。 */
    public static Instant termStart(Instant at) {
        LocalDate date = at.atZone(CAMPUS_ZONE).toLocalDate();
        LocalDate start = termKey(at).endsWith("FALL")
                ? LocalDate.of(date.getMonthValue() == 1 ? date.getYear() - 1 : date.getYear(), 8, 1)
                : LocalDate.of(date.getYear(), 2, 1);
        return start.atStartOfDay(CAMPUS_ZONE).toInstant();
    }
}
