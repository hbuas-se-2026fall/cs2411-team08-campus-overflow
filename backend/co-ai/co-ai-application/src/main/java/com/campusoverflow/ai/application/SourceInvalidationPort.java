package com.campusoverflow.ai.application;

import java.time.Instant;

/**
 * B10-3：资料来源失效钩子（ISP 窄接口）。
 * MaterialService 在停用/换版令来源失效后调用它，为引用该来源的已发布答案生成 SOURCE_INVALID 复核任务。
 * 实现由 SourceInvalidationService 提供；兼容构造器给 NO-OP，避免破坏既有测试。
 */
public interface SourceInvalidationPort {

    void onMaterialInvalidated(long materialId, long courseId, Instant now);
}
