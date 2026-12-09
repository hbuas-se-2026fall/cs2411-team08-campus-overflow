package com.campusoverflow.bootstrap.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.bootstrap.outbox.OutboxRelay;
import com.campusoverflow.discovery.application.DuplicateCandidateService;
import com.campusoverflow.discovery.application.DuplicateMergeView;
import com.campusoverflow.discovery.domain.duplicate.DuplicateStatus;
import com.campusoverflow.identity.infrastructure.crypto.FieldEncryptor;
import com.campusoverflow.qa.application.query.PermissionsView;
import com.campusoverflow.qa.application.query.QuestionDetailView;
import com.campusoverflow.qa.application.query.QuestionQueryService;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ConflictException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.domain.NotFoundException;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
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
 * B13-2 / B13-3 合并入口集成测试（真实 MySQL + Flyway）：
 * 候选条件更新、跨上下文调用 qa、合并后详情可读带跳转目标、事件投递后的投影与通知。
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.session.SessionAutoConfiguration",
        "co.task.poll-interval-ms=60000",
        "co.outbox.poll-interval-ms=60000"
})
class DuplicateMergeIT {

    @Container
    @ServiceConnection
    static MySQLContainer<?> mysql = new MySQLContainer<>(DockerImageName.parse("mysql:8.0.39"))
            .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci");

    private static final Instant NOW = Instant.parse("2026-12-10T02:00:00Z");
    private static final long COURSE = 100L;
    private static final long TEACHER_ID = 9L;
    private static final long STUDENT_ID = 8L;
    private static final long SOURCE_AUTHOR = 1L;
    private static final long TARGET_AUTHOR = 2L;
    private static final Actor TEACHER = new Actor(TEACHER_ID, "张老师", Role.TEACHER);
    private static final Actor STUDENT = new Actor(STUDENT_ID, "罗同学", Role.STUDENT);
    private static final String REASON = "与目标问题重复，回答更完整";

    @Autowired
    DuplicateCandidateService duplicates;

    @Autowired
    QuestionQueryService queries;

    @Autowired
    OutboxRelay relay;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    FieldEncryptor encryptor;

    private long sourceId;
    private long targetId;

    @BeforeEach
    void seed() {
        for (String table : List.of("qa_question_merge", "qa_vote", "qa_comment", "qa_answer",
                "qa_question_tag", "qa_question", "dis_duplicate_candidate", "dis_notification",
                "dis_search_doc", "outbox_event", "processed_event", "id_course_member", "id_course", "id_user")) {
            jdbc.update("DELETE FROM " + table);
        }
        user(TEACHER_ID, "T0009", "张老师", "TEACHER");
        user(STUDENT_ID, "2024117131", "罗同学", "STUDENT");
        course();
        member(TEACHER_ID, "TEACHER");

        sourceId = question(SOURCE_AUTHOR, "红黑树插入后为什么必须旋转？");
        targetId = question(TARGET_AUTHOR, "红黑树插入后必须旋转的原因是什么？");
        answer(sourceId, 10L);
        answer(sourceId, 11L);
        answer(targetId, 12L);
        vote(100L, sourceId);
        vote(101L, sourceId);
        vote(100L, targetId);
        vote(102L, targetId);
        jdbc.update("UPDATE qa_question q SET q.answer_count = (SELECT COUNT(*) FROM qa_answer a"
                + " WHERE a.question_id = q.id AND a.deleted_at IS NULL),"
                + " q.score = (SELECT COALESCE(SUM(v.value), 0) FROM qa_vote v"
                + " WHERE v.target_type = 'QUESTION' AND v.target_id = q.id)");
        candidate("PENDING");
        searchDoc(sourceId, SOURCE_AUTHOR, false);
        searchDoc(targetId, TARGET_AUTHOR, false);
    }

    @Test
    @DisplayName("确认合并：候选置 MERGED、回答迁移、源题详情带 mergedIntoQuestionId")
    void mergeMarksCandidateAndKeepsSourceReadable() {
        DuplicateMergeView view = duplicates.merge(targetId, sourceId, REASON, TEACHER);

        assertThat(view.alreadyMerged()).isFalse();
        assertThat(view.movedAnswers()).isEqualTo(2);
        assertThat(view.movedVotes()).isEqualTo(1);
        assertThat(view.droppedVotes()).isEqualTo(1);

        assertThat(count("SELECT answer_count FROM qa_question WHERE id = ?", targetId)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", sourceId)).isZero();

        assertThat(status()).isEqualTo(DuplicateStatus.MERGED.name());
        assertThat(jdbc.queryForObject("SELECT handled_by FROM dis_duplicate_candidate", Long.class))
                .isEqualTo(TEACHER_ID);

        QuestionDetailView detail = queries.detail(sourceId, null);
        assertThat(detail.mergedIntoQuestionId()).isEqualTo(targetId);
        assertThat(detail.permissions()).isEqualTo(PermissionsView.NONE);
        assertThat(detail.answers()).isEmpty();
    }

    @Test
    @DisplayName("重复确认：alreadyMerged=true，不重复迁移回答")
    void repeatedMergeIsIdempotent() {
        duplicates.merge(targetId, sourceId, REASON, TEACHER);
        DuplicateMergeView again = duplicates.merge(targetId, sourceId, REASON, TEACHER);

        assertThat(again.alreadyMerged()).isTrue();
        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", targetId)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM qa_question_merge WHERE source_question_id = ?", sourceId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("事件投递后：源题退出搜索投影，源题作者收到合并通知")
    void eventsUpdateSearchIndexAndNotifySourceAuthor() {
        duplicates.merge(targetId, sourceId, REASON, TEACHER);
        relay.relay();

        assertThat(count("SELECT COUNT(*) FROM dis_search_doc WHERE question_id = ? AND deleted = TRUE", sourceId))
                .isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM dis_search_doc WHERE question_id = ? AND deleted = FALSE", targetId))
                .isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM dis_notification WHERE recipient_id = ? AND type = 'QUESTION_MERGED'",
                SOURCE_AUTHOR)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT link FROM dis_notification WHERE type = 'QUESTION_MERGED'",
                String.class)).isEqualTo("/questions/" + targetId);
    }

    @Test
    @DisplayName("源题悬赏未关闭：422 DIS-1014，候选保持 PENDING")
    void openBountyBlocksMerge() {
        searchDoc(sourceId, SOURCE_AUTHOR, true);

        assertThatThrownBy(() -> duplicates.merge(targetId, sourceId, REASON, TEACHER))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("悬赏");
        assertThat(status()).isEqualTo(DuplicateStatus.PENDING.name());
        assertThat(count("SELECT COUNT(*) FROM qa_answer WHERE question_id = ?", sourceId)).isEqualTo(2);
    }

    @Test
    @DisplayName("候选已被忽略：409 DIS-1012，问题保持原样")
    void dismissedCandidateCannotBeMerged() {
        jdbc.update("UPDATE dis_duplicate_candidate SET status = 'DISMISSED', handled_by = ?, handled_at = ?",
                TEACHER_ID, Timestamp.from(NOW));

        assertThatThrownBy(() -> duplicates.merge(targetId, sourceId, REASON, TEACHER))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("已被忽略");
        assertThat(count("SELECT answer_count FROM qa_question WHERE id = ?", targetId)).isEqualTo(1);
    }

    @Test
    @DisplayName("该问题对没有候选：404（必须经候选确认）")
    void missingCandidateIsNotFound() {
        jdbc.update("DELETE FROM dis_duplicate_candidate");

        assertThatThrownBy(() -> duplicates.merge(targetId, sourceId, REASON, TEACHER))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining("重复候选");
    }

    @Test
    @DisplayName("学生与未加入课程的教师：403")
    void nonManagersAreForbidden() {
        assertThatThrownBy(() -> duplicates.merge(targetId, sourceId, REASON, STUDENT))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("无权");
        assertThatThrownBy(() -> duplicates.merge(targetId, sourceId, REASON,
                new Actor(9999L, "外校老师", Role.TEACHER)))
                .isInstanceOf(ForbiddenException.class);
        assertThat(count("SELECT COUNT(*) FROM qa_question_merge")).isZero();
    }

    // ---------- 夹具 ----------

    private void user(long id, String username, String displayName, String role) {
        String email = username + "@campus.edu";
        jdbc.update("INSERT INTO id_user (id, username, display_name, email_cipher, email_hash, password_hash,"
                        + " role, status, verified, created_at, version) VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', TRUE, ?, 0)",
                id, username, displayName, encryptor.encrypt(email), encryptor.digest(email), "hash", role,
                Timestamp.from(NOW));
    }

    private void course() {
        jdbc.update("INSERT INTO id_course (id, code, name, term, teacher_id, created_at)"
                + " VALUES (?, 'CS101', '数据结构', '2026-FALL', ?, ?)",
                COURSE, TEACHER_ID, Timestamp.from(NOW));
    }

    private void member(long userId, String role) {
        jdbc.update("INSERT INTO id_course_member (course_id, user_id, role, joined_at) VALUES (?, ?, ?, ?)",
                COURSE, userId, role, Timestamp.from(NOW));
    }

    private long question(long authorId, String title) {
        jdbc.update("INSERT INTO qa_question (author_id, course_id, title, body, status, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, 'OPEN', ?, ?)",
                authorId, COURSE, title, "希望有直观解释，最好能给个反例。",
                Timestamp.from(NOW), Timestamp.from(NOW));
        long id = lastId("qa_question");
        jdbc.update("INSERT INTO qa_question_tag (question_id, tag) VALUES (?, '数据结构')", id);
        return id;
    }

    private void answer(long questionId, long authorId) {
        jdbc.update("INSERT INTO qa_answer (question_id, author_id, body, created_at, updated_at)"
                        + " VALUES (?, ?, ?, ?, ?)", questionId, authorId, "关键在于黑高这个不变量。",
                Timestamp.from(NOW), Timestamp.from(NOW));
    }

    private void vote(long voterId, long questionId) {
        jdbc.update("INSERT INTO qa_vote (voter_id, target_type, target_id, value, updated_at)"
                + " VALUES (?, 'QUESTION', ?, 1, ?)", voterId, questionId, Timestamp.from(NOW));
    }

    private void candidate(String status) {
        jdbc.update("INSERT INTO dis_duplicate_candidate (course_id, source_question_id, target_question_id,"
                        + " similarity, shared_tags, status, detected_at) VALUES (?, ?, ?, 0.8200, '数据结构', ?, ?)",
                COURSE, sourceId, targetId, status, Timestamp.from(NOW));
    }

    private void searchDoc(long questionId, long authorId, boolean bountyOpen) {
        jdbc.update("INSERT INTO dis_search_doc (question_id, course_id, author_id, title, body_text, tag_count,"
                        + " score, answer_count, accepted, bounty_open, deleted, created_at, last_activity_at)"
                        + " VALUES (?, ?, ?, '问题', '正文', 1, 0, 0, FALSE, ?, FALSE, ?, ?)"
                        + " ON DUPLICATE KEY UPDATE bounty_open = VALUES(bounty_open)",
                questionId, COURSE, authorId, bountyOpen, Timestamp.from(NOW), Timestamp.from(NOW));
    }

    private String status() {
        return jdbc.queryForObject("SELECT status FROM dis_duplicate_candidate", String.class);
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
