package com.campusoverflow.ai.interfaces;

import com.campusoverflow.ai.application.AiRunService;
import com.campusoverflow.ai.application.AiRunView;
import com.campusoverflow.ai.application.ChunkView;
import com.campusoverflow.ai.application.CourseChunkReader;
import com.campusoverflow.ai.application.MaterialService;
import com.campusoverflow.ai.application.MaterialView;
import com.campusoverflow.ai.application.SubmitDraftCommand;
import com.campusoverflow.ai.domain.CourseChunkLookup;
import com.campusoverflow.qa.api.AnswerRef;
import com.campusoverflow.qa.api.QaQueryApi;
import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.List;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * AI MCP Server 暴露给 Python langgraph agent 的工具集（B09 E7，分层反转通道纪律）。
 * 3 个只读工具 + 1 个唯一写入口 submit_answer_draft；绝不注册投票/采纳/发积分等写业务工具。
 * 每个工具入口用 (actorId, runId) 校验任务归属，防止 agent 越权操作他人任务。
 */
@Component
public class AiTools {

    private final AiRunService runs;
    private final MaterialService materials;
    private final CourseChunkReader chunks;
    private final CourseChunkLookup chunkLookup;
    private final QaQueryApi qa;

    public AiTools(AiRunService runs, MaterialService materials, CourseChunkReader chunks,
                   CourseChunkLookup chunkLookup, QaQueryApi qa) {
        this.runs = runs;
        this.materials = materials;
        this.chunks = chunks;
        this.chunkLookup = chunkLookup;
        this.qa = qa;
    }

    @Tool(name = "find_course_materials", description = "列出任务所属课程可作为证据来源的已就绪/已发布课程资料元数据")
    public List<MaterialView> findCourseMaterials(
            @ToolParam(description = "AI 任务 ID") long runId,
            @ToolParam(description = "请求者用户 ID（须为任务发起人）") long actorId) {
        AiRunView run = runs.assertToolAccess(runId, actorId);
        return materials.usableByCourse(run.courseId());
    }

    @Tool(name = "load_chunk", description = "按块 ID 读取证据块正文与引用定位（章节/页码/偏移）；块须属于任务课程")
    public ChunkView loadChunk(
            @ToolParam(description = "证据块 ID") long chunkId,
            @ToolParam(description = "AI 任务 ID") long runId,
            @ToolParam(description = "请求者用户 ID") long actorId) {
        AiRunView run = runs.assertToolAccess(runId, actorId);
        if (!chunkLookup.allBelongToCourse(List.of(chunkId), run.courseId())) {
            throw new BusinessRuleException("AI-4009", "证据块不属于任务课程");
        }
        return chunks.findById(chunkId)
                .orElseThrow(() -> new BusinessRuleException("AI-4009", "证据块不存在"));
    }

    @Tool(name = "find_endorsed_answers", description = "查询某问题的教师认证答案（只读）；可用于补充可信证据")
    public List<AnswerRef> findEndorsedAnswers(
            @ToolParam(description = "问题 ID") long questionId,
            @ToolParam(description = "AI 任务 ID") long runId,
            @ToolParam(description = "请求者用户 ID") long actorId) {
        AiRunView run = runs.assertToolAccess(runId, actorId);
        if (questionId != run.questionId()) {
            throw new BusinessRuleException("AI-4009", "问题 ID 与任务不匹配");
        }
        return qa.findEndorsedAnswers(questionId);
    }

    @Tool(name = "submit_answer_draft", description =
            "唯一写入口：提交带引用的 AI 答案草稿交 Java 终审；终审通过后落 PENDING 草稿（不发奖励、学生不可见）")
    public Map<String, Object> submitAnswerDraft(
            @ToolParam(description = "AI 任务 ID") long runId,
            @ToolParam(description = "请求者用户 ID") long actorId,
            @ToolParam(description = "带引用标记的 Markdown 答案正文") String content,
            @ToolParam(description = "引用块 ID 列表（须为已读取的授权证据块）") List<Long> citations,
            @ToolParam(description = "本次实际读取的证据块 ID 列表") List<Long> evidenceChunkIds,
            @ToolParam(description = "证据是否充分（false 应走结构化拒答而非提交）") boolean sufficient) {
        runs.submitDraft(new SubmitDraftCommand(runId, actorId, content, citations, evidenceChunkIds, sufficient));
        return Map.of("accepted", true, "runId", runId);
    }
}
