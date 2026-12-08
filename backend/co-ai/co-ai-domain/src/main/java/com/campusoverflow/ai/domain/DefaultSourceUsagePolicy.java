package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.BusinessRuleException;

/** 默认来源许可：只有未失效且状态允许的资料版本才可用于新回答/学生读取；发布仅限 READY。 */
public class DefaultSourceUsagePolicy implements SourceUsagePolicy {

    @Override
    public void assertAllowed(Usage usage, Material material) {
        if (material == null) {
            throw new BusinessRuleException("AI-4016", "资料不存在");
        }
        if (material.validTo() != null) {
            throw new BusinessRuleException("AI-4016", "资料版本已失效");
        }
        switch (usage) {
            case PUBLISH -> {
                if (material.status() != MaterialStatus.READY) {
                    throw new BusinessRuleException("AI-4016", "仅就绪版本可发布");
                }
            }
            case NEW_ANSWER, READ_STUDENT -> {
                if (!material.status().isUsableAsSource()) {
                    throw new BusinessRuleException("AI-4016", "资料状态不允许该用途：" + material.status());
                }
            }
        }
    }
}
