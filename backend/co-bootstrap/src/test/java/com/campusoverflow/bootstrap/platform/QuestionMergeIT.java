package com.campusoverflow.bootstrap.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.qa.api.MergeQuestionsApi;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeQuestionsCommand;
import com.campusoverflow.qa.api.MergeQuestionsApi.MergeResult;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.NotFoundException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * B13-1 问题合并集成测试（真实 MySQL + Flyway）：验证迁移后的行归属、计数重算、
 * 合并留痕与幂等，以及策略拒绝路径不会留下半成品数据。
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "co.task.poll-interval-ms=60000"
})
class QuestionMergeIT {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.39"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    private static final Instant NOW = Instant.parse("2026-12-10T02:00:00Z");
    private static final long OPERATOR = 9L;
    private static final long COURSE = 100L;

    @Autowired
    MergeQuestionsApi mergeApi;

    @Autowired
    JdbcTemplate jdbc;

    private long sourceId;
    private long targetId;
    private long sourceAnswerId;

    @BeforeEach
    void seed() {
        for (String table : List.of("qa_question_merge", "qa_vote", "qa_comment", "qa_answer",
                "qa_question_tag", "qa_question")) {
            jdbc.update("DELETE FROM " + table);
        }
        sourceId = question(1L, COURSE, "红黑树插入后为什么必须旋转？");
        targetId = question(2L, COURSE, "红黑树插入后必须旋转的原因是什么？");
        sourceAnswerId = answer(sourceId, 10L);
        answer(sourceId, 11L);
        answer(targetId, 12L);
        // 源题得分 2；目标题得分 2，其中 voter 100 在源题也投过（合并时源票被丢弃）
        vote(100L, sourceId, 1);
        vote(101L, sourceId, 1);
        vote(100L, targetId, 1);
        vote(102L, targetId, 1);
        comment("QUESTION", sourceId, sourceId, 10L);
        comment("ANSWER", sourceAnswerId, sourceId, 11L);
        tag(sourceId, "算法");
        jdbc.update("UPDATE qa_question q SET q.answer_count = (SELECT COUNT(*) FROM qa_answer a"
                + " WHERE a.question_id = q.id AND a.deleted_at IS NULL),"
                + " q.score = (SELECT COALESCE(SUM(v.value), 0) FROM qa_vote v"
                + " WHERE v.target_type = 'QUESTION' AND v.target_id = q.id)");
    }

    @Test
    @DisplayName("合并后：回答/评论整体迁移，票按同人去重，计数重算，源题留 merged_into")
    void mergeMovesRowsAndRecomputesCounters() {
        MergeResult result = mergeApi.merge(command(false));

        assertThat(result.alreadyMerged()).isFalse();
        assertThat(result.movedAnswers()).isEqualTo(2);
        assertThat(result.movedComments()).isEqualTo(2);
        assertThat(result.movedVotes()).isEqualTo(1);
        assertThat(result.droppedVotes()).isEqualTo(1);

        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", targetId)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", sourceId)).isZero();
        assertThat(count("SELECT COUNT(*) FROM qa_comment WHERE question_id = ?", targetId)).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM qa_comment WHERE question_id = ?", sourceId)).isZero();

        Map<String, Object> merged = jdbc.queryForMap("SELECT merged_into, deleted_at, status, score,"
                + " answer_count FROM qa_question WHERE id = ?", sourceId);
        assertThat(merged.get("merged_into")).isEqualTo(targetId);
        assertThat(merged.get("deleted_at")).isNotNull();
        assertThat(merged.get("status")).isEqualTo("DELETED");
        assertThat(merged.get("score")).isEqualTo(0);
        assertThat(merged.get("answer_count")).isEqualTo(0);

        // 目标题：3 个回答、3 张问题票（voter 100/101/102）
        assertThat(count("SELECT answer_count FROM qa_question WHERE id = ?", targetId)).isEqualTo(3);
        assertThat(count("SELECT score FROM qa_question WHERE id = ?", targetId)).isEqualTo(3);

        Map<String, Object> trace = jdbc.queryForMap("SELECT target_question_id, candidate_id, moved_answers,"
                + " moved_comments, moved_votes, dropped_votes, reason, merged_by FROM qa_question_merge"
                + " WHERE source_question_id = ?", sourceId);
        assertThat(trace.get("target_question_id")).isEqualTo(targetId);
        assertThat(trace.get("candidate_id")).isEqualTo(7L);
        assertThat(trace.get("moved_answers")).isEqualTo(2);
        assertThat(trace.get("dropped_votes")).isEqualTo(1);
        assertThat(trace.get("reason")).isEqualTo("与目标问题重复，回答更完整");
        assertThat(trace.get("merged_by")).isEqualTo(OPERATOR);

        // 目标题标签：原有「数据结构」+ 源题独有「算法」
        assertThat(count("SELECT COUNT(*) FROM qa_question_tag WHERE question_id = ?", targetId)).isEqualTo(2);
    }

    @Test
    @DisplayName("重复调用幂等：返回首次统计，回答数不再增长、留痕仍是一行")
    void repeatedMergeIsIdempotent() {
        MergeResult first = mergeApi.merge(command(false));
        MergeResult again = mergeApi.merge(command(false));

        assertThat(again.alreadyMerged()).isTrue();
        assertThat(again.movedAnswers()).isEqualTo(first.movedAnswers());
        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", targetId)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM qa_question_merge WHERE source_question_id = ?", sourceId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("源题已有采纳答案：拒绝合并，且不产生任何迁移")
    void rejectsSourceWithAcceptedAnswer() {
        jdbc.update("UPDATE qa_question SET accepted_answer_id = ? WHERE id = ?", sourceAnswerId, sourceId);

        assertThatThrownBy(() -> mergeApi.merge(command(false)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("采纳");

        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", sourceId)).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM qa_question_merge")).isZero();
    }

    @Test
    @DisplayName("源题有进行中的悬赏：拒绝合并")
    void rejectsSourceWithOpenBounty() {
        assertThatThrownBy(() -> mergeApi.merge(command(true)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("悬赏");

        assertThat(count("SELECT COUNT(*) FROM qa_question_merge")).isZero();
    }

    @Test
    @DisplayName("跨课程合并被拒绝")
    void rejectsCrossCourse() {
        long otherCourseTarget = question(3L, 200L, "另一门课里红黑树旋转的等价问题");

        assertThatThrownBy(() -> mergeApi.merge(new MergeQuestionsCommand(sourceId, otherCourseTarget,
                OPERATOR, "跨课程合并", false, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("同一课程");
    }

    @Test
    @DisplayName("合并到自身被拒绝")
    void rejectsSameQuestion() {
        assertThatThrownBy(() -> mergeApi.merge(new MergeQuestionsCommand(sourceId, sourceId,
                OPERATOR, "合并到自身", false, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("自身");
    }

    @Test
    @DisplayName("目标问题不存在：404")
    void rejectsMissingTarget() {
        assertThatThrownBy(() -> mergeApi.merge(new MergeQuestionsCommand(sourceId, 999_999L,
                OPERATOR, "目标不存在", false, null)))
                .isInstanceOf(NotFoundException.class);
    }

    // ---------- 夹具 ----------

    private MergeQuestionsCommand command(boolean sourceHasOpenBounty) {
        return new MergeQuestionsCommand(sourceId, targetId, OPERATOR, "与目标问题重复，回答更完整",
                sourceHasOpenBounty, 7L);
    }

    private long question(long authorId, long courseId, String title) {
        jdbc.update("INSERT INTO qa_question (author_id, course_id, title, body, status, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, 'OPEN', ?, ?)",
                authorId, courseId, title, "希望有直观解释，最好能给个反例。",
                Timestamp.from(NOW), Timestamp.from(NOW));
        long id = lastId("qa_question");
        // 领域对象重建要求 1–5 个标签，夹具统一给一个默认标签
        tag(id, "数据结构");
        return id;
    }

    private long answer(long questionId, long authorId) {
        jdbc.update("INSERT INTO qa_answer (question_id, author_id, body, created_at, updated_at)"
                + " VALUES (?, ?, ?, ?, ?)", questionId, authorId, "关键在于黑高这个不变量。",
                Timestamp.from(NOW), Timestamp.from(NOW));
        return lastId("qa_answer");
    }

    private void vote(long voterId, long questionId, int value) {
        jdbc.update("INSERT INTO qa_vote (voter_id, target_type, target_id, value, updated_at)"
                + " VALUES (?, 'QUESTION', ?, ?, ?)", voterId, questionId, value, Timestamp.from(NOW));
    }

    private void comment(String targetType, long targetId, long questionId, long authorId) {
        jdbc.update("INSERT INTO qa_comment (target_type, target_id, question_id, author_id, body, created_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?)", targetType, targetId, questionId, authorId,
                "补充一句：建议先画图。", Timestamp.from(NOW));
    }

    private void tag(long questionId, String tag) {
        jdbc.update("INSERT INTO qa_question_tag (question_id, tag) VALUES (?, ?)", questionId, tag);
    }

    private long lastId(String table) {
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM " + table, Long.class);
        return id == null ? 0 : id;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
