package com.campusoverflow.qa.api;

/**
 * Q&A 上下文对外的写入口（发布语言）：把审核通过的 AI 草稿发布为正式回答。
 * co-ai 只依赖本接口，不接触 qa 的领域模型与数据表（FF-2 / ADR-008）。
 */
public interface AiAnswerPublishApi {

    /** 返回新发布的 qa_answer.id；与调用方处于同一本地事务。 */
    long publish(AiAnswerPublishCommand command);
}
