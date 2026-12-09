package com.campusoverflow.discovery.domain.weekly;

/** 标签计数（周报热门标签）。 */
public record TagCount(String tag, long questionCount) {

    public TagCount {
        if (tag == null || tag.isBlank()) {
            throw new IllegalArgumentException("tag 不能为空");
        }
        if (questionCount < 0) {
            throw new IllegalArgumentException("questionCount 不能为负");
        }
    }
}
