package com.campusoverflow.qa.domain.merge;

import com.campusoverflow.qa.domain.Question;
import com.campusoverflow.qa.domain.Tags;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * 重复问题合并规则——纯函数，只回答「能不能合、合完目标题的标签是什么」，不碰持久化。
 *
 * <p>首版边界：只允许同课程合并；源题已有采纳答案或进行中的悬赏一律拒绝，
 * 让操作者先手工收尾，避免合并产生无法回滚的中间态；目标题已有采纳答案允许
 * （合并只是把源题的回答追加进来，不动目标的采纳引用）。
 *
 * <p>幂等：源题已合并到<b>同一</b>目标时返回 {@link MergePlan#alreadyMerged}，
 * 已合并到<b>其他</b>目标时抛 {@code QA-1039}——合并不可逆，不能改嫁。
 */
public class QuestionMergePolicy {

    public MergePlan plan(Question source, Question target, boolean sourceHasOpenBounty) {
        if (Objects.equals(source.id(), target.id())) {
            throw new BusinessRuleException("QA-1033", "不能把问题合并到自身");
        }
        if (source.mergedInto() != null) {
            if (source.mergedInto().equals(target.id())) {
                return MergePlan.alreadyMerged(source.id(), target.id());
            }
            throw new ConflictException("QA-1039", "该问题已合并到其他问题，合并不可逆");
        }
        ensureUsable(source);
        ensureUsable(target);
        if (source.courseId() == null || !source.courseId().equals(target.courseId())) {
            throw new BusinessRuleException("QA-1034", "只能合并同一课程下的问题");
        }
        if (source.acceptedAnswerId() != null) {
            throw new BusinessRuleException("QA-1036", "源问题已有采纳答案，请先取消采纳再合并");
        }
        if (sourceHasOpenBounty) {
            throw new BusinessRuleException("QA-1037", "源问题有进行中的悬赏，请先结算或关闭后再合并");
        }
        return MergePlan.apply(source.id(), target.id(), addedTags(target.tags(), source.tags()));
    }

    /** 目标标签原样保留在前，源标签按原顺序补齐空位，超出上限的部分丢弃。 */
    private List<String> addedTags(Tags target, Tags source) {
        LinkedHashSet<String> merged = new LinkedHashSet<>(target.names());
        List<String> added = new ArrayList<>();
        for (String tag : source.names()) {
            if (merged.size() >= Tags.MAX) {
                break;
            }
            if (merged.add(tag)) {
                added.add(tag);
            }
        }
        return added;
    }

    private void ensureUsable(Question question) {
        if (question.isDeleted() || question.isModerationHidden()) {
            throw new BusinessRuleException("QA-1035", "问题不存在或当前不可参与合并");
        }
    }
}
