package com.campusoverflow.qa.api;

import java.time.Instant;
import java.util.List;

/**
 * Q&amp;A 上下文对外的课程活动统计（教学周报的数据来源）。
 *
 * <p>与 {@link QaQueryApi} 分开：单题读取与窗口聚合是两类客户端需求，
 * 拆开可避免统计变更波及 AI 知识库等既有调用方（ISP）。
 */
public interface QaActivityApi {

    /**
     * 课程在 {@code [from, to)} 区间内的问答活动快照。
     * 已软删除与治理隐藏的内容不计入，与读模型的可见性口径保持一致。
     */
    CourseActivity activity(long courseId, Instant from, Instant to);

    /**
     * @param newQuestions        区间内新增问题数
     * @param newAnswers          区间内新增回答数
     * @param acceptedAnswers     区间内新增回答中已被采纳的数量（采纳为当前状态，无历史时间点）
     * @param unresolvedQuestions 课程当前未解决问题存量（无采纳答案）
     * @param topTags             区间内新增问题的热门标签，按问题数降序
     */
    record CourseActivity(long newQuestions, long newAnswers, long acceptedAnswers,
                          long unresolvedQuestions, List<TagCount> topTags) {

        public CourseActivity {
            topTags = List.copyOf(topTags);
        }
    }

    record TagCount(String tag, long questionCount) {
    }
}
