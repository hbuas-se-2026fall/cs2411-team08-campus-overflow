package com.campusoverflow.discovery.domain.duplicate;

import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 重复问题候选的判定规则（纯规则引擎，可解释、可单测）。
 *
 * <p>为什么用「标题字二元 Jaccard」而不是向量检索：重复问题的核心特征是标题几乎同义，
 * 中文标题用字符二元组（bigram）做集合相似度即可稳定命中；相比引入 embedding，
 * 它零依赖、结果确定、可向教师解释「为什么判为重复」。标签重叠作为辅助证据随候选一起展示，
 * 不参与打分——同标签不同题（如都属于「数据结构」）太常见，作为门槛会淹没真实重复。
 */
public final class DuplicateCandidatePolicy {

    /** 默认相似度门槛：标题字符二元 Jaccard ≥ 0.5。 */
    public static final double DEFAULT_MIN_SIMILARITY = 0.5;

    private static final int SIMILARITY_SCALE = 4;

    private DuplicateCandidatePolicy() {
    }

    /** 标题相似度：小写化、去符号后按字符二元组求 Jaccard。 */
    public static double titleSimilarity(String left, String right) {
        String a = normalize(left);
        String b = normalize(right);
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        if (a.equals(b)) {
            return 1.0;
        }
        Set<String> gramsA = bigrams(a);
        Set<String> gramsB = bigrams(b);
        if (gramsA.isEmpty() || gramsB.isEmpty()) {
            return 0.0;
        }
        int shared = 0;
        for (String gram : gramsA) {
            if (gramsB.contains(gram)) {
                shared++;
            }
        }
        int union = gramsA.size() + gramsB.size() - shared;
        return union == 0 ? 0.0 : round((double) shared / union);
    }

    /**
     * 在课程内两两比对，返回达到门槛的候选对。
     *
     * <p>输出顺序：相似度降序 → 源问题 ID 升序 → 目标问题 ID 升序，保证同一批数据每次扫描结果一致
     * （前端翻页与测试断言都依赖这个确定性）。
     */
    public static List<Match> detect(List<QuestionProfile> profiles, double minSimilarity, int limit) {
        if (minSimilarity <= 0 || minSimilarity > 1) {
            throw new BusinessRuleException("DIS-1010", "相似度门槛需在 0–1 之间");
        }
        if (limit < 1) {
            throw new BusinessRuleException("DIS-1003", "返回条数需大于 0");
        }
        List<QuestionProfile> ordered = profiles.stream()
                .sorted((x, y) -> Long.compare(x.questionId(), y.questionId()))
                .toList();
        List<Match> matches = new java.util.ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            for (int j = i + 1; j < ordered.size(); j++) {
                QuestionProfile source = ordered.get(i);
                QuestionProfile target = ordered.get(j);
                double similarity = titleSimilarity(source.title(), target.title());
                if (similarity + 1e-9 < minSimilarity) {
                    continue;
                }
                matches.add(new Match(source.questionId(), target.questionId(), similarity,
                        sharedTags(source.tags(), target.tags())));
            }
        }
        return matches.stream()
                .sorted(java.util.Comparator
                        .comparingDouble(Match::similarity).reversed()
                        .thenComparingLong(Match::sourceQuestionId)
                        .thenComparingLong(Match::targetQuestionId))
                .limit(limit)
                .toList();
    }

    /** 共享标签（按字典序），作为教师判断的辅助证据。 */
    public static List<String> sharedTags(List<String> left, List<String> right) {
        Set<String> other = new HashSet<>(right);
        return left.stream().filter(other::contains).distinct().sorted().toList();
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder text = new StringBuilder(raw.length());
        raw.toLowerCase(java.util.Locale.ROOT).codePoints()
                .filter(Character::isLetterOrDigit)
                .forEach(text::appendCodePoint);
        return text.toString();
    }

    private static Set<String> bigrams(String text) {
        Set<String> grams = new HashSet<>();
        for (int i = 0; i + 2 <= text.length(); i++) {
            grams.add(text.substring(i, i + 2));
        }
        return grams;
    }

    private static double round(double value) {
        double factor = Math.pow(10, SIMILARITY_SCALE);
        return Math.round(value * factor) / factor;
    }

    /** 一对候选问题及其判定依据。 */
    public record Match(long sourceQuestionId, long targetQuestionId, double similarity,
                        List<String> sharedTags) {
    }
}
