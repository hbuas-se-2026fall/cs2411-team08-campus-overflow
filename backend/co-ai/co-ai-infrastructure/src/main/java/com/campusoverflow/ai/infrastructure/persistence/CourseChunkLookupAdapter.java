package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.domain.CourseChunkLookup;
import java.util.Collection;
import java.util.StringJoiner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * CourseChunkLookup 的 JDBC 实现：ai_chunk 由 B08 建表、Python 写入，Java 侧只读归属校验。
 * 用原生 SQL（ai_chunk 无 JPA 实体，避免为只读计数引入聚合）；逻辑外键，无物理约束。
 */
@Repository
public class CourseChunkLookupAdapter implements CourseChunkLookup {

    private final JdbcTemplate jdbc;

    public CourseChunkLookupAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean allBelongToCourse(Collection<Long> chunkIds, long courseId) {
        if (chunkIds == null || chunkIds.isEmpty()) {
            return false;
        }
        StringJoiner placeholders = new StringJoiner(",", "(", ")");
        Object[] args = new Object[chunkIds.size() + 1];
        args[0] = courseId;
        int i = 1;
        for (Long id : chunkIds) {
            placeholders.add("?");
            args[i++] = id;
        }
        String sql = "SELECT COUNT(*) FROM ai_chunk WHERE course_id = ? AND id IN " + placeholders;
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count != null && count == chunkIds.size();
    }

    @Override
    public boolean allUsableBelongToCourse(Collection<Long> chunkIds, long courseId) {
        if (chunkIds == null || chunkIds.isEmpty()) {
            return false;
        }
        StringJoiner placeholders = new StringJoiner(",", "(", ")");
        Object[] args = new Object[chunkIds.size() + 1];
        args[0] = courseId;
        int i = 1;
        for (Long id : chunkIds) {
            placeholders.add("?");
            args[i++] = id;
        }
        // B10-1：只认未失效且来源状态允许的块；防止停用/旧版本资料继续被引用
        String sql = "SELECT COUNT(*) FROM ai_chunk c JOIN ai_material m ON m.id = c.material_id "
                + "WHERE c.course_id = ? AND c.valid_to IS NULL "
                + "AND m.status IN ('READY','PUBLISHED') AND m.valid_to IS NULL "
                + "AND c.id IN " + placeholders;
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count != null && count == chunkIds.size();
    }
}
