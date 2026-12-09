package com.campusoverflow.discovery.application;

/** 共性难点标签：同标签下未解决条数，帮助教师判断是否成建制补课。 */
public record GapTagClusterView(String tag, int openCount) {
}
