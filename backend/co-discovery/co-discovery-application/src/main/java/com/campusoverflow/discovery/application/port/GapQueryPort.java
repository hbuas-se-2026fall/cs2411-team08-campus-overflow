package com.campusoverflow.discovery.application.port;

import com.campusoverflow.discovery.domain.gap.GapCandidate;
import java.time.Instant;
import java.util.List;

/**
 * 困惑点读端口：实现从搜索投影（dis_search_doc / dis_question_tag）取数，
 * 领域与应用层不感知具体表结构与 SQL。
 */
public interface GapQueryPort {

    /** 课程内该时间点之后仍有活动、且未被删除/治理隐藏的问题快照。 */
    List<GapCandidate> loadCandidates(long courseId, Instant since);

    boolean existsInCourse(long questionId, long courseId);
}
