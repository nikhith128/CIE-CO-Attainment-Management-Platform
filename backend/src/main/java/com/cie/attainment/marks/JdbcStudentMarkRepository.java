package com.cie.attainment.marks;

import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation over {@code student_marks}. */
@Repository
public class JdbcStudentMarkRepository implements StudentMarkRepository {

    private static final String COLUMNS =
            "id, student_id, assessment_id, question_id, obtained_marks, max_marks,"
                    + " mark_status, entry_source, import_job_id, remarks, created_at, updated_at";

    private static final RowMapper<StudentMark> ROW_MAPPER = (rs, rowNum) -> new StudentMark(
            rs.getObject("id", UUID.class),
            rs.getObject("student_id", UUID.class),
            rs.getObject("assessment_id", UUID.class),
            rs.getObject("question_id", UUID.class),
            rs.getBigDecimal("obtained_marks"),
            rs.getBigDecimal("max_marks"),
            MarkStatus.valueOf(rs.getString("mark_status")),
            EntrySource.valueOf(rs.getString("entry_source")),
            rs.getObject("import_job_id", UUID.class),
            rs.getString("remarks"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcStudentMarkRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<StudentMark> findByAssessmentId(UUID assessmentId) {
        return jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM student_marks"
                        + " WHERE assessment_id = :assessmentId AND deleted_at IS NULL"
                        + " ORDER BY student_id ASC, question_id ASC",
                new MapSqlParameterSource("assessmentId", assessmentId),
                ROW_MAPPER);
    }

    @Override
    public long currentRevision(UUID assessmentId) {
        Long rev = jdbc.queryForObject(
                "SELECT coalesce(floor(extract(epoch from max(updated_at)) * 1000)::bigint, 0)"
                        + " FROM student_marks"
                        + " WHERE assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource("assessmentId", assessmentId),
                Long.class);
        return rev == null ? 0L : rev;
    }

    @Override
    public void upsert(StudentMark mark, UUID actorId) {
        jdbc.update(
                "INSERT INTO student_marks (id, student_id, assessment_id, question_id,"
                        + " obtained_marks, max_marks, mark_status, entry_source,"
                        + " import_job_id, remarks, updated_by)"
                        + " VALUES (:id, :studentId, :assessmentId, :questionId,"
                        + " :obtainedMarks, :maxMarks, :markStatus, :entrySource,"
                        + " :importJobId, :remarks, :actorId)"
                        + " ON CONFLICT (student_id, assessment_id, question_id)"
                        + " WHERE deleted_at IS NULL"
                        + " DO UPDATE SET"
                        + "   obtained_marks = EXCLUDED.obtained_marks,"
                        + "   max_marks = EXCLUDED.max_marks,"
                        + "   mark_status = EXCLUDED.mark_status,"
                        + "   entry_source = EXCLUDED.entry_source,"
                        + "   import_job_id = EXCLUDED.import_job_id,"
                        + "   remarks = EXCLUDED.remarks,"
                        + "   updated_by = EXCLUDED.updated_by",
                new MapSqlParameterSource()
                        .addValue("id", mark.id())
                        .addValue("studentId", mark.studentId())
                        .addValue("assessmentId", mark.assessmentId())
                        .addValue("questionId", mark.questionId())
                        .addValue("obtainedMarks", mark.obtainedMarks(), Types.NUMERIC)
                        .addValue("maxMarks", mark.maxMarks())
                        .addValue("markStatus", mark.markStatus().name())
                        .addValue("entrySource", mark.entrySource().name())
                        .addValue("importJobId", mark.importJobId(), Types.OTHER)
                        .addValue("remarks", mark.remarks(), Types.VARCHAR)
                        .addValue("actorId", actorId));
    }
}
