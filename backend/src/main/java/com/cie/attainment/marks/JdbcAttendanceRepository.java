package com.cie.attainment.marks;

import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation over {@code attendance}. */
@Repository
public class JdbcAttendanceRepository implements AttendanceRepository {

    private static final String COLUMNS =
            "att.id, att.student_id, s.usn, s.full_name, att.course_id,"
                    + " att.academic_year_id, att.semester_id, att.assessment_id,"
                    + " att.attended_classes, att.conducted_classes, att.attendance_percent,"
                    + " att.entry_source, att.import_job_id, att.created_at, att.updated_at";

    private static final RowMapper<AttendanceRecord> ROW_MAPPER = (rs, rowNum) ->
            new AttendanceRecord(
                    rs.getObject("id", UUID.class),
                    rs.getObject("student_id", UUID.class),
                    rs.getString("usn"),
                    rs.getString("full_name"),
                    rs.getObject("course_id", UUID.class),
                    rs.getObject("academic_year_id", UUID.class),
                    rs.getObject("semester_id", UUID.class),
                    rs.getObject("assessment_id", UUID.class),
                    rs.getInt("attended_classes"),
                    rs.getInt("conducted_classes"),
                    rs.getBigDecimal("attendance_percent"),
                    EntrySource.valueOf(rs.getString("entry_source")),
                    rs.getObject("import_job_id", UUID.class),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAttendanceRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AttendanceRecord> findByCourseOffering(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID assessmentId) {
        return jdbc.query(
                "SELECT " + COLUMNS
                        + " FROM attendance att"
                        + " JOIN students s ON s.id = att.student_id"
                        + " JOIN courses c ON c.id = att.course_id"
                        + " JOIN departments d ON d.id = c.department_id"
                        + " WHERE d.institution_id = :institutionId"
                        + "   AND att.course_id = :courseId"
                        + "   AND att.academic_year_id = :academicYearId"
                        + "   AND att.semester_id = :semesterId"
                        + "   AND att.assessment_id IS NOT DISTINCT FROM :assessmentId"
                        + "   AND att.deleted_at IS NULL AND s.deleted_at IS NULL"
                        + "   AND c.deleted_at IS NULL AND d.deleted_at IS NULL"
                        + " ORDER BY s.usn ASC",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId)
                        .addValue("assessmentId", assessmentId, Types.OTHER),
                ROW_MAPPER);
    }

    @Override
    public long currentRevision(
            UUID courseId, UUID academicYearId, UUID semesterId, UUID assessmentId) {
        Long rev = jdbc.queryForObject(
                "SELECT coalesce(floor(extract(epoch from max(updated_at)) * 1000)::bigint, 0)"
                        + " FROM attendance"
                        + " WHERE course_id = :courseId"
                        + "   AND academic_year_id = :academicYearId"
                        + "   AND semester_id = :semesterId"
                        + "   AND assessment_id IS NOT DISTINCT FROM :assessmentId"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId)
                        .addValue("assessmentId", assessmentId, Types.OTHER),
                Long.class);
        return rev == null ? 0L : rev;
    }

    @Override
    public void upsert(AttendanceRecord record, UUID actorId) {
        jdbc.update(
                "INSERT INTO attendance (id, student_id, course_id, academic_year_id,"
                        + " semester_id, assessment_id, attended_classes, conducted_classes,"
                        + " entry_source, import_job_id, updated_by)"
                        + " VALUES (:id, :studentId, :courseId, :academicYearId, :semesterId,"
                        + " :assessmentId, :attended, :conducted, :entrySource, :importJobId, :actorId)"
                        + " ON CONFLICT (student_id, course_id, academic_year_id, semester_id, assessment_id)"
                        + " WHERE deleted_at IS NULL"
                        + " DO UPDATE SET"
                        + "   attended_classes = EXCLUDED.attended_classes,"
                        + "   conducted_classes = EXCLUDED.conducted_classes,"
                        + "   entry_source = EXCLUDED.entry_source,"
                        + "   import_job_id = EXCLUDED.import_job_id,"
                        + "   updated_by = EXCLUDED.updated_by",
                new MapSqlParameterSource()
                        .addValue("id", record.id())
                        .addValue("studentId", record.studentId())
                        .addValue("courseId", record.courseId())
                        .addValue("academicYearId", record.academicYearId())
                        .addValue("semesterId", record.semesterId())
                        .addValue("assessmentId", record.assessmentId(), Types.OTHER)
                        .addValue("attended", record.attendedClasses())
                        .addValue("conducted", record.conductedClasses())
                        .addValue("entrySource", record.entrySource().name())
                        .addValue("importJobId", record.importJobId(), Types.OTHER)
                        .addValue("actorId", actorId));
    }
}
