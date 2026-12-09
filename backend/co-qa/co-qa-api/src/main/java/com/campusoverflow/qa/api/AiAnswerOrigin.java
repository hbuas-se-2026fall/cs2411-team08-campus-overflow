package com.campusoverflow.qa.api;

/**
 * AI 回答成稿来源（发布语言）。
 *
 * <p>审核教师可以原样发布草稿，也可以改过再发；前者正文就是模型输出（source=AI，进入「AI 参考」区），
 * 后者是教师署名的人工修订（source=AI_ASSISTED，进入普通回答列表）。
 * 由 co-ai 判定后随 {@link AiAnswerPublishCommand} 下发，qa 只负责落库，不重复做文本比对。
 */
public enum AiAnswerOrigin {

    /** 草稿原文未修改：答案真身是模型生成内容。 */
    DRAFT_UNCHANGED,

    /** 审核教师修订过正文：答案真身是教师内容，AI 仅作辅助。 */
    REVIEWER_EDITED
}
