package com.campusoverflow.discovery.domain.weekly;

import java.time.LocalDate;
import java.util.Optional;

public interface WeeklyReportRepository {

    Optional<WeeklyReport> find(long courseId, LocalDate weekStart);

    /**
     * 幂等落表：同课程同周已存在时返回既有快照，不覆盖。
     * 周报是教学记录，重复请求不应改写已固化的统计值。
     */
    WeeklyReport saveIfAbsent(WeeklyReport report);
}
