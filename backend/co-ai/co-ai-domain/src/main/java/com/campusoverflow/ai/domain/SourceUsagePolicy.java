package com.campusoverflow.ai.domain;

/**
 * 来源外发许可策略（B10-1）：统一判断资料版本是否允许用于某类用途。
 * 领域层纯 Java，不依赖 Spring；实现也在领域层，避免策略散落在各用例。
 */
public interface SourceUsagePolicy {

    enum Usage {
        NEW_ANSWER,
        PUBLISH,
        READ_STUDENT
    }

    void assertAllowed(Usage usage, Material material);
}
