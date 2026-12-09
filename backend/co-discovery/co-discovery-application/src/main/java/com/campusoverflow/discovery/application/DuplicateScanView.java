package com.campusoverflow.discovery.application;

import java.util.List;

/**
 * 一次重复候选扫描的结果。
 *
 * @param detected 本次命中的候选对数
 * @param created  新落库的候选数
 * @param updated  已存在候选被刷新相似度/证据的条数（处置状态不变）
 */
public record DuplicateScanView(int detected, int created, int updated, List<DuplicateCandidateView> items) {
}
