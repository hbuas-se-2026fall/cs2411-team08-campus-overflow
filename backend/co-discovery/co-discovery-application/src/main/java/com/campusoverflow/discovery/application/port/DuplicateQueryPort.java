package com.campusoverflow.discovery.application.port;

import com.campusoverflow.discovery.application.DuplicateCandidateView;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.discovery.domain.duplicate.QuestionProfile;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 重复候选读端口：候选判定输入（问题快照）、页面展示（带标题的候选列表），
 * 以及合并前的投影状态查询（课程归属 + 悬赏是否开放）。
 */
public interface DuplicateQueryPort {

    /** 课程内该时间点之后仍有活动、且未被删除/治理隐藏的问题快照。 */
    List<QuestionProfile> loadProfiles(long courseId, Instant since);

    /** 指定状态的候选，按相似度降序，带上两侧问题标题。 */
    List<DuplicateCandidateView> loadCandidates(long courseId, DuplicateStatus status, int limit);

    /**
     * 投影中的问题状态（读 {@code dis_search_doc}，不跨上下文访问 {@code qa_*}）。
     *
     * <p>用于合并前的两道判定：课程归属决定教学权限，悬赏标志决定能否直接合并。
     * 投影里没有该问题（从未索引）时返回空，调用方按「问题不存在或不可见」处理。
     */
    Optional<ProjectedQuestion> findProjected(long questionId);

    /**
     * @param courseId   课程，全局问题为空
     * @param bountyOpen 是否有进行中的悬赏（由 Bounty 事件维护的投影值，qa 侧仍会兜底校验）
     */
    record ProjectedQuestion(Long courseId, boolean bountyOpen) {
    }
}
