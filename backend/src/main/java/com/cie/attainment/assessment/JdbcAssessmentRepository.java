package com.cie.attainment.assessment;

import com.cie.attainment.common.persistence.SqlSort;
import java.sql.Date;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation over {@code assessments}. */
@Repository
public class JdbcAssessmentRepository implements AssessmentRepository {

    private static final String COLUMNS =
            "a.id, a.course_id, c.department_id, a.academic_year_id, a.semester_id, a.section_id,"
                    + " a.config_id, a.parent_assessment_id, a.assessment_type, a.assessment_category,"
                    + " a.assessment_name, a.component_label, a.assessment_date, a.status,"
                    + " a.max_marks, a.weightage, a.choice_rule::text AS choice_rule_json,"
                    + " a.locked_at, a.published_at, a.created_at, a.updated_at";

    private static final String FROM =
            " FROM assessments a"
                    + " JOIN courses c ON c.id = a.course_id"
                    + " JOIN departments d ON d.id = c.department_id"
                    + " WHERE d.institution_id = :institutionId"
                    + "   AND a.deleted_at IS NULL AND c.deleted_at IS NULL AND d.deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "a.id",
            "assessmentName", "a.assessment_name",
            "assessmentType", "a.assessment_type",
            "assessmentDate", "a.assessment_date",
            "status", "a.status",
            "createdAt", "a.created_at",
            "updatedAt", "a.updated_at");

    private static final RowMapper<Assessment> ROW_MAPPER = (rs, rowNum) -> new Assessment(
            rs.getObject("id", UUID.class),
            rs.getObject("course_id", UUID.class),
            rs.getObject("department_id", UUID.class),
            rs.getObject("academic_year_id", UUID.class),
            rs.getObject("semester_id", UUID.class),
            rs.getObject("section_id", UUID.class),
            rs.getObject("config_id", UUID.class),
            rs.getObject("parent_assessment_id", UUID.class),
            rs.getString("assessment_type"),
            AssessmentCategory.valueOf(rs.getString("assessment_category")),
            rs.getString("assessment_name"),
            rs.getString("component_label"),
            rs.getDate("assessment_date") == null
                    ? null
                    : rs.getDate("assessment_date").toLocalDate(),
            AssessmentStatus.valueOf(rs.getString("status")),
            rs.getBigDecimal("max_marks"),
            rs.getBigDecimal("weightage"),
            rs.getString("choice_rule_json"),
            rs.getTimestamp("locked_at") == null ? null : rs.getTimestamp("locked_at").toInstant(),
            rs.getTimestamp("published_at") == null
                    ? null
                    : rs.getTimestamp("published_at").toInstant(),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAssessmentRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page<Assessment> findByCourse(
            UUID institutionId,
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            AssessmentStatus status,
            Pageable pageable) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("academicYearId", academicYearId, Types.OTHER)
                .addValue("semesterId", semesterId, Types.OTHER)
                .addValue("sectionId", sectionId, Types.OTHER)
                .addValue("status", status == null ? null : status.name(), Types.VARCHAR)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        StringBuilder where = new StringBuilder(FROM + " AND a.course_id = :courseId");
        if (academicYearId != null) {
            where.append(" AND a.academic_year_id = :academicYearId");
        }
        if (semesterId != null) {
            where.append(" AND a.semester_id = :semesterId");
        }
        if (sectionId != null) {
            where.append(" AND a.section_id = :sectionId");
        }
        if (status != null) {
            where.append(" AND a.status = :status");
        }

        List<Assessment> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                params,
                ROW_MAPPER);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<Assessment> findById(UUID institutionId, UUID id) {
        List<Assessment> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND a.id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsDuplicateName(
            UUID courseId,
            UUID academicYearId,
            UUID semesterId,
            UUID sectionId,
            String assessmentName,
            UUID excludeId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM assessments"
                        + " WHERE course_id = :courseId"
                        + "   AND academic_year_id = :academicYearId"
                        + "   AND semester_id = :semesterId"
                        + "   AND section_id IS NOT DISTINCT FROM :sectionId"
                        + "   AND lower(assessment_name) = lower(:assessmentName)"
                        + "   AND deleted_at IS NULL"
                        + "   AND (:excludeId IS NULL OR id <> :excludeId)",
                new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("academicYearId", academicYearId)
                        .addValue("semesterId", semesterId)
                        .addValue("sectionId", sectionId, Types.OTHER)
                        .addValue("assessmentName", assessmentName)
                        .addValue("excludeId", excludeId, Types.OTHER),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public boolean hasMarks(UUID assessmentId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM student_marks"
                        + " WHERE assessment_id = :assessmentId AND deleted_at IS NULL",
                new MapSqlParameterSource("assessmentId", assessmentId),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public void insert(Assessment assessment, UUID actorId) {
        jdbc.update(
                "INSERT INTO assessments (id, course_id, academic_year_id, semester_id, section_id,"
                        + " config_id, parent_assessment_id, assessment_type, assessment_category,"
                        + " assessment_name, component_label, assessment_date, status, max_marks,"
                        + " weightage, choice_rule, locked_at, published_at, updated_by)"
                        + " VALUES (:id, :courseId, :academicYearId, :semesterId, :sectionId,"
                        + " :configId, :parentAssessmentId, :assessmentType, :assessmentCategory,"
                        + " :assessmentName, :componentLabel, :assessmentDate, :status, :maxMarks,"
                        + " :weightage, CAST(:choiceRule AS jsonb), :lockedAt, :publishedAt, :actorId)",
                new MapSqlParameterSource()
                        .addValue("id", assessment.id())
                        .addValue("courseId", assessment.courseId())
                        .addValue("academicYearId", assessment.academicYearId())
                        .addValue("semesterId", assessment.semesterId())
                        .addValue("sectionId", assessment.sectionId(), Types.OTHER)
                        .addValue("configId", assessment.configId(), Types.OTHER)
                        .addValue("parentAssessmentId", assessment.parentAssessmentId(), Types.OTHER)
                        .addValue("assessmentType", assessment.assessmentType())
                        .addValue("assessmentCategory", assessment.assessmentCategory().name())
                        .addValue("assessmentName", assessment.assessmentName())
                        .addValue("componentLabel", assessment.componentLabel(), Types.VARCHAR)
                        .addValue(
                                "assessmentDate",
                                assessment.assessmentDate() == null
                                        ? null
                                        : Date.valueOf(assessment.assessmentDate()),
                                Types.DATE)
                        .addValue("status", assessment.status().name())
                        .addValue("maxMarks", assessment.maxMarks())
                        .addValue("weightage", assessment.weightage(), Types.NUMERIC)
                        .addValue(
                                "choiceRule",
                                assessment.choiceRuleJson() == null
                                        ? "{}"
                                        : assessment.choiceRuleJson())
                        .addValue(
                                "lockedAt",
                                assessment.lockedAt() == null
                                        ? null
                                        : Timestamp.from(assessment.lockedAt()),
                                Types.TIMESTAMP)
                        .addValue(
                                "publishedAt",
                                assessment.publishedAt() == null
                                        ? null
                                        : Timestamp.from(assessment.publishedAt()),
                                Types.TIMESTAMP)
                        .addValue("actorId", actorId));
    }

    @Override
    public void update(Assessment assessment, UUID actorId) {
        jdbc.update(
                "UPDATE assessments"
                        + " SET section_id = :sectionId,"
                        + "     parent_assessment_id = :parentAssessmentId,"
                        + "     assessment_type = :assessmentType,"
                        + "     assessment_category = :assessmentCategory,"
                        + "     assessment_name = :assessmentName,"
                        + "     component_label = :componentLabel,"
                        + "     assessment_date = :assessmentDate,"
                        + "     max_marks = :maxMarks,"
                        + "     weightage = :weightage,"
                        + "     choice_rule = CAST(:choiceRule AS jsonb),"
                        + "     updated_by = :actorId"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", assessment.id())
                        .addValue("sectionId", assessment.sectionId(), Types.OTHER)
                        .addValue("parentAssessmentId", assessment.parentAssessmentId(), Types.OTHER)
                        .addValue("assessmentType", assessment.assessmentType())
                        .addValue("assessmentCategory", assessment.assessmentCategory().name())
                        .addValue("assessmentName", assessment.assessmentName())
                        .addValue("componentLabel", assessment.componentLabel(), Types.VARCHAR)
                        .addValue(
                                "assessmentDate",
                                assessment.assessmentDate() == null
                                        ? null
                                        : Date.valueOf(assessment.assessmentDate()),
                                Types.DATE)
                        .addValue("maxMarks", assessment.maxMarks())
                        .addValue("weightage", assessment.weightage(), Types.NUMERIC)
                        .addValue(
                                "choiceRule",
                                assessment.choiceRuleJson() == null
                                        ? "{}"
                                        : assessment.choiceRuleJson())
                        .addValue("actorId", actorId));
    }

    @Override
    public void updateStatus(
            UUID id,
            AssessmentStatus status,
            Instant publishedAt,
            Instant lockedAt,
            UUID actorId) {
        jdbc.update(
                "UPDATE assessments"
                        + " SET status = :status,"
                        + "     published_at = :publishedAt,"
                        + "     locked_at = :lockedAt,"
                        + "     updated_by = :actorId"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("status", status.name())
                        .addValue(
                                "publishedAt",
                                publishedAt == null ? null : Timestamp.from(publishedAt),
                                Types.TIMESTAMP)
                        .addValue(
                                "lockedAt",
                                lockedAt == null ? null : Timestamp.from(lockedAt),
                                Types.TIMESTAMP)
                        .addValue("actorId", actorId));
    }

    @Override
    public void softDelete(UUID id, UUID actorId) {
        jdbc.update(
                "UPDATE assessments SET deleted_at = now(), updated_by = :actorId"
                        + " WHERE id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("id", id).addValue("actorId", actorId));
    }
}
