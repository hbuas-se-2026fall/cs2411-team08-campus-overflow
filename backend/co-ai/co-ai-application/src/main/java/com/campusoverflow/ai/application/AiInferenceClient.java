package com.campusoverflow.ai.application;

/**
 * 推理发起端口：Java（业务主脑）→ Python（推理子脑）的 REST 通道（B09 E1/E2）。
 * 实现须带内部令牌（E8）；Python 侧异步执行，推理结果经 MCP 唯一写入口回写。
 */
public interface AiInferenceClient {

    /** 发起推理（异步语义：Python 受理即返回，不等待推理完成）。 */
    void dispatch(long runId, long questionId, long courseId, long questionVersion, long actorId, String questionTitle);

    /** 触发资料解析入库（B09 联调补齐：上传后派发 Python 解析分块嵌入，结果经内部回调回写状态）。 */
    void dispatchIngest(long materialId, long courseId, String storagePath);

    /** B10-1：派发入库时带上资料版本与来源哈希。 */
    default void dispatchIngest(long materialId, long courseId, String storagePath,
                                int versionNo, String sourceHash) {
        dispatchIngest(materialId, courseId, storagePath);
    }

    /** B10-1：资料失效/删除时清理对应 Qdrant 向量。 */
    default void disposeIngest(long materialId, long courseId) {
        // 默认无操作：测试桩与未接入 Python 的环境不因清理失败而阻塞状态机
    }
}
