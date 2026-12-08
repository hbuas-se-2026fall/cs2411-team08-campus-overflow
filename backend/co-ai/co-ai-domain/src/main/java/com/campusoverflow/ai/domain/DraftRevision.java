package com.campusoverflow.ai.domain;

import com.campusoverflow.shared.domain.Guard;
import java.time.Instant;

/** 草稿修订留痕（B10 方案 D2）：保存原文、审核后正文与发布出的正式回答 ID。 */
public record DraftRevision(
        long id,
        long draftId,
        long reviewerId,
        String originalContent,
        String revisedContent,
        Long publishedAnswerId,
        Instant createdAt) {

    public static DraftRevision record(long draftId, long reviewerId, String original, String revised,
                                       Long publishedAnswerId, Instant now) {
        Guard.requireNonNull(now, "AI-4013", "修订时间");
        return new DraftRevision(0, draftId, reviewerId,
                Guard.requireText(original, 1, 30000, "AI-4013", "草稿原文"),
                Guard.requireText(revised, 1, 30000, "AI-4013", "修订正文"),
                publishedAnswerId, now);
    }

    public static DraftRevision reconstitute(long id, long draftId, long reviewerId, String original,
                                             String revised, Long publishedAnswerId, Instant createdAt) {
        return new DraftRevision(id, draftId, reviewerId, original, revised, publishedAnswerId, createdAt);
    }
}
