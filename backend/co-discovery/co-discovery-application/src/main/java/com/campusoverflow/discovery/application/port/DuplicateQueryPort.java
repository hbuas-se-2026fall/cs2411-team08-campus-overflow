package com.campusoverflow.discovery.application.port;

import com.campusoverflow.discovery.application.DuplicateCandidateView;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.discovery.domain.duplicate.QuestionProfile;
import java.time.Instant;
import java.util.List;

/**
 * 重复候选读端口：候选判定输入（问题快照）与页面展示（带标题的候选列表）。
 */
public interface DuplicateQueryPort {

    /** 课程内该时间点之后仍有活动、且未被删除/治理隐藏的问题快照。 */
    List<QuestionProfile> loadProfiles(long courseId, Instant since);

    /** 指定状态的候选，按相似度降序，带上两侧问题标题。 */
    List<DuplicateCandidateView> loadCandidates(long courseId, DuplicateStatus status, int limit);
}
