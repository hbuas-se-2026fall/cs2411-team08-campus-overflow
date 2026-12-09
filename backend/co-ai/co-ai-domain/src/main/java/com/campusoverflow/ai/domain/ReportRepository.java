package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import java.time.Instant;
import java.util.Optional;

/** 举报聚合持久化端口（B10-3）。 */
public interface ReportRepository {

    Report save(Report report);

    Optional<Report> findById(long id);

    /** 教师按课程查举报，可按状态过滤，分页。 */
    PageResult<Report> findByCourse(long courseId, ReportStatus status, PageRequest page);

    /**
     * 查可合并的既有举报：同 (targetType, targetId, reasonType)、状态 OPEN、创建时间晚于 since。
     * 命中则并入该举报；不命中则新建。
     */
    Optional<Report> findMergeable(ReportTargetType targetType, long targetId,
                                   ReportReasonType reasonType, Instant since);

    Optional<Report> findByReviewTaskId(long reviewTaskId);
}
