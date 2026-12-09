package com.campusoverflow.ai.infrastructure.persistence;

import com.campusoverflow.ai.application.ChunkView;
import com.campusoverflow.ai.application.CourseChunkReader;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** CourseChunkReader 的 JDBC 实现：ai_chunk 只读，无 JPA 实体（与 CourseChunkLookup 同款）。 */
@Repository
public class CourseChunkReaderAdapter implements CourseChunkReader {

    private final JdbcTemplate jdbc;

    public CourseChunkReaderAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ChunkView> findById(long chunkId) {
        String sql = "SELECT id, material_id, course_id, content, chapter, page_no, start_offset, end_offset "
                + "FROM ai_chunk WHERE id = ? AND valid_to IS NULL";
        return jdbc.query(sql, rs -> {
            if (!rs.next()) {
                return Optional.empty();
            }
            return Optional.of(new ChunkView(
                    rs.getLong("id"), rs.getLong("material_id"), rs.getLong("course_id"),
                    rs.getString("content"), rs.getString("chapter"),
                    (Integer) rs.getObject("page_no"), (Integer) rs.getObject("start_offset"),
                    (Integer) rs.getObject("end_offset")));
        }, chunkId);
    }
}
