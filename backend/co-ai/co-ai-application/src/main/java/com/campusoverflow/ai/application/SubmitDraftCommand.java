package com.campusoverflow.ai.application;

import java.util.List;

/**
 * 唯一写入口的提交命令（Python agent 经 MCP submit_answer_draft 提交）。
 * citations 为 chunk_id 列表；evidenceChunkIds 为本次推理实际读取的授权证据块。
 * Java 终审：citations ⊆ evidenceChunkIds，且两者全部归属任务绑定的课程。
 */
public record SubmitDraftCommand(
        long runId,
        long actorId,
        String content,
        List<Long> citations,
        List<Long> evidenceChunkIds,
        boolean sufficient) {
}
