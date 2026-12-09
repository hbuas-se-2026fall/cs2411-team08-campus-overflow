package com.campusoverflow.discovery.domain.weekly;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.WeekFields;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 教学周窗口：ISO 周（周一 00:00 UTC 起，至下周一 00:00 止，右开区间）。
 *
 * <p>周报以「周」为主键的一部分，周的定义必须唯一且可解释，因此收敛成本值对象，
 * 由它统一负责周次解析、边界换算与序列化标签（如 {@code 2026-W49}）。
 */
public final class WeekWindow {

    private static final Pattern ISO_WEEK = Pattern.compile("(\\d{4})-W(\\d{1,2})");

    private final LocalDate start;

    private WeekWindow(LocalDate start) {
        this.start = start;
    }

    /** 由周一日期构造（落库时读回来的路径）。 */
    public static WeekWindow ofStart(LocalDate monday) {
        if (monday == null) {
            throw new BusinessRuleException("DIS-1006", "周窗口起点不能为空");
        }
        if (monday.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new BusinessRuleException("DIS-1006", "周窗口必须从周一开始");
        }
        return new WeekWindow(monday);
    }

    /** 指定日期所在周。 */
    public static WeekWindow containing(LocalDate date) {
        return new WeekWindow(date.with(DayOfWeek.MONDAY));
    }

    /** 解析 {@code 2026-W49} 形式的 ISO 周次标签。 */
    public static WeekWindow parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessRuleException("DIS-1006", "周次不能为空，格式如 2026-W49");
        }
        Matcher matcher = ISO_WEEK.matcher(raw.trim().toUpperCase(java.util.Locale.ROOT));
        if (!matcher.matches()) {
            throw new BusinessRuleException("DIS-1006", "周次格式应为 2026-W49");
        }
        int year = Integer.parseInt(matcher.group(1));
        int week = Integer.parseInt(matcher.group(2));
        if (week < 1 || week > 53) {
            throw new BusinessRuleException("DIS-1006", "周次需在 W01–W53 之间");
        }
        LocalDate monday = LocalDate.of(year, 1, 4)
                .with(WeekFields.ISO.dayOfWeek(), 1)
                .plusWeeks(week - 1L);
        WeekWindow window = WeekWindow.ofStart(monday);
        // 例如 2026-W53 不存在时会被算到下一年第 1 周，必须挡住以免周次错位
        if (!window.label().equals(year + "-W" + String.format("%02d", week))) {
            throw new BusinessRuleException("DIS-1006", year + " 年不存在第 " + week + " 周");
        }
        return window;
    }

    /** 最近一个已经结束的完整周（本周尚未结束，不能进周报）。 */
    public static WeekWindow latestComplete(Instant now) {
        return containing(LocalDate.ofInstant(now, ZoneOffset.UTC)).previous();
    }

    public WeekWindow previous() {
        return new WeekWindow(start.minusWeeks(1));
    }

    public LocalDate start() {
        return start;
    }

    /** 周结束日（含），便于页面展示。 */
    public LocalDate endInclusive() {
        return start.plusDays(6);
    }

    public LocalDate endExclusive() {
        return start.plusWeeks(1);
    }

    public Instant from() {
        return start.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    public Instant to() {
        return endExclusive().atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    public boolean contains(Instant instant) {
        return instant != null && !instant.isBefore(from()) && instant.isBefore(to());
    }

    /** ISO 周次标签，如 {@code 2026-W49}。 */
    public String label() {
        return start.get(WeekFields.ISO.weekBasedYear()) + "-W"
                + String.format("%02d", start.get(WeekFields.ISO.weekOfWeekBasedYear()));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof WeekWindow window && start.equals(window.start);
    }

    @Override
    public int hashCode() {
        return Objects.hash(start);
    }

    @Override
    public String toString() {
        return label();
    }
}
