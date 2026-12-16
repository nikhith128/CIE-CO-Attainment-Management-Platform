package com.cie.attainment.actionplan;

import com.cie.attainment.common.persistence.SqlSort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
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

@Repository
public class JdbcActionPlanRepository implements ActionPlanRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private static final String PLAN_COLUMNS =
            "id, institution_id, department_id, course_id, academic_year_id, semester_id,"
                    + " course_outcome_id, program_outcome_id, previous_plan_id, calculation_run_id,"
                    + " title, target_value, attained_value, gap_value, observation, status,"
                    + " author_user_id, reviewer_user_id, reviewed_at, review_comments,"
                    + " ai_generated, source_metrics::text AS source_metrics_text,"
                    + " ai_metadata::text AS ai_metadata_text, created_at, updated_at";

    private static final String ACTION_COLUMNS =
            "id, action_plan_id, sequence_no, action_text, owner_user_id, due_date, status,"
                    + " action_taken, change_observed, completed_at, created_at, updated_at";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "title", "title",
            "status", "status",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<ActionPlan> planMapper = this::mapPlan;

    public JdbcActionPlanRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public Page<ActionPlan> findPageByCourse(
            UUID institutionId, UUID courseId, ActionPlanStatus status, UUID academicYearId, Pageable pageable) {
        StringBuilder where = new StringBuilder(
                " FROM action_plans WHERE institution_id = :institutionId"
                        + " AND course_id = :courseId AND deleted_at IS NULL");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("courseId", courseId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
        appendFilters(where, params, status, academicYearId);
        return queryPage(where.toString(), params, pageable);
    }

    @Override
    public Page<ActionPlan> findPageByDepartment(
            UUID institutionId, UUID departmentId, ActionPlanStatus status, UUID academicYearId, Pageable pageable) {
        StringBuilder where = new StringBuilder(
                " FROM action_plans WHERE institution_id = :institutionId"
                        + " AND department_id = :departmentId AND deleted_at IS NULL");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("departmentId", departmentId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
        appendFilters(where, params, status, academicYearId);
        return queryPage(where.toString(), params, pageable);
    }

    @Override
    public Optional<ActionPlan> findById(UUID institutionId, UUID planId) {
        List<ActionPlan> rows = jdbc.query(
                "SELECT " + PLAN_COLUMNS + " FROM action_plans"
                        + " WHERE institution_id = :institutionId AND id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", planId),
                planMapper);
        return rows.stream().findFirst();
    }

    @Override
    public void insertPlan(ActionPlan plan, UUID actorId) {
        jdbc.update(
                "INSERT INTO action_plans ("
                        + " id, institution_id, department_id, course_id, academic_year_id, semester_id,"
                        + " course_outcome_id, program_outcome_id, previous_plan_id, calculation_run_id,"
                        + " title, target_value, attained_value, observation, status, author_user_id,"
                        + " reviewer_user_id, reviewed_at, review_comments,"
                        + " ai_generated, source_metrics, ai_metadata, updated_by)"
                        + " VALUES ("
                        + " :id, :institutionId, :departmentId, :courseId, :academicYearId, :semesterId,"
                        + " :courseOutcomeId, :programOutcomeId, :previousPlanId, :calculationRunId,"
                        + " :title, :targetValue, :attainedValue, :observation, :status, :authorUserId,"
                        + " :reviewerUserId, :reviewedAt, :reviewComments,"
                        + " :aiGenerated, CAST(:sourceMetrics AS jsonb), CAST(:aiMetadata AS jsonb), :updatedBy)",
                planParams(plan, actorId));
    }

    @Override
    public void updatePlan(ActionPlan plan, UUID actorId) {
        jdbc.update(
                "UPDATE action_plans SET"
                        + " semester_id = :semesterId,"
                        + " course_outcome_id = :courseOutcomeId,"
                        + " program_outcome_id = :programOutcomeId,"
                        + " previous_plan_id = :previousPlanId,"
                        + " calculation_run_id = :calculationRunId,"
                        + " title = :title,"
                        + " target_value = :targetValue,"
                        + " attained_value = :attainedValue,"
                        + " observation = :observation,"
                        + " status = :status,"
                        + " reviewer_user_id = :reviewerUserId,"
                        + " reviewed_at = :reviewedAt,"
                        + " review_comments = :reviewComments,"
                        + " ai_generated = :aiGenerated,"
                        + " source_metrics = CAST(:sourceMetrics AS jsonb),"
                        + " ai_metadata = CAST(:aiMetadata AS jsonb),"
                        + " updated_by = :updatedBy"
                        + " WHERE id = :id AND institution_id = :institutionId AND deleted_at IS NULL",
                planParams(plan, actorId));
    }

    @Override
    public List<ActionPlanAction> findActions(UUID actionPlanId) {
        return jdbc.query(
                "SELECT " + ACTION_COLUMNS + " FROM action_plan_actions"
                        + " WHERE action_plan_id = :actionPlanId AND deleted_at IS NULL"
                        + " ORDER BY sequence_no ASC, id ASC",
                new MapSqlParameterSource("actionPlanId", actionPlanId),
                JdbcActionPlanRepository::mapAction);
    }

    @Override
    public Optional<ActionPlanAction> findAction(UUID actionPlanId, UUID actionId) {
        List<ActionPlanAction> rows = jdbc.query(
                "SELECT " + ACTION_COLUMNS + " FROM action_plan_actions"
                        + " WHERE action_plan_id = :actionPlanId AND id = :id AND deleted_at IS NULL",
                new MapSqlParameterSource("actionPlanId", actionPlanId).addValue("id", actionId),
                JdbcActionPlanRepository::mapAction);
        return rows.stream().findFirst();
    }

    @Override
    public boolean existsActionSequence(UUID actionPlanId, int sequenceNo, UUID excludeActionId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM action_plan_actions"
                        + " WHERE action_plan_id = :actionPlanId"
                        + "   AND sequence_no = :sequenceNo"
                        + "   AND deleted_at IS NULL"
                        + "   AND (:excludeId IS NULL OR id <> :excludeId)",
                new MapSqlParameterSource()
                        .addValue("actionPlanId", actionPlanId)
                        .addValue("sequenceNo", sequenceNo)
                        .addValue("excludeId", excludeActionId, Types.OTHER),
                Integer.class);
        return count != null && count > 0;
    }

    @Override
    public void insertAction(ActionPlanAction action, UUID actorId) {
        jdbc.update(
                "INSERT INTO action_plan_actions ("
                        + " id, action_plan_id, sequence_no, action_text, owner_user_id, due_date,"
                        + " status, action_taken, change_observed, completed_at, updated_by)"
                        + " VALUES ("
                        + " :id, :actionPlanId, :sequenceNo, :actionText, :ownerUserId, :dueDate,"
                        + " :status, :actionTaken, :changeObserved, :completedAt, :updatedBy)",
                actionParams(action, actorId));
    }

    @Override
    public void updateAction(ActionPlanAction action, UUID actorId) {
        jdbc.update(
                "UPDATE action_plan_actions SET"
                        + " sequence_no = :sequenceNo,"
                        + " action_text = :actionText,"
                        + " owner_user_id = :ownerUserId,"
                        + " due_date = :dueDate,"
                        + " status = :status,"
                        + " action_taken = :actionTaken,"
                        + " change_observed = :changeObserved,"
                        + " completed_at = :completedAt,"
                        + " updated_by = :updatedBy"
                        + " WHERE id = :id AND action_plan_id = :actionPlanId AND deleted_at IS NULL",
                actionParams(action, actorId));
    }

    private void appendFilters(
            StringBuilder where, MapSqlParameterSource params, ActionPlanStatus status, UUID academicYearId) {
        if (status != null) {
            where.append(" AND status = :status");
            params.addValue("status", status.name());
        }
        if (academicYearId != null) {
            where.append(" AND academic_year_id = :academicYearId");
            params.addValue("academicYearId", academicYearId);
        }
    }

    private Page<ActionPlan> queryPage(String where, MapSqlParameterSource params, Pageable pageable) {
        List<ActionPlan> rows = jdbc.query(
                "SELECT " + PLAN_COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                params,
                planMapper);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, params, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    private MapSqlParameterSource planParams(ActionPlan p, UUID actorId) {
        return new MapSqlParameterSource()
                .addValue("id", p.id())
                .addValue("institutionId", p.institutionId())
                .addValue("departmentId", p.departmentId())
                .addValue("courseId", p.courseId(), Types.OTHER)
                .addValue("academicYearId", p.academicYearId())
                .addValue("semesterId", p.semesterId(), Types.OTHER)
                .addValue("courseOutcomeId", p.courseOutcomeId(), Types.OTHER)
                .addValue("programOutcomeId", p.programOutcomeId(), Types.OTHER)
                .addValue("previousPlanId", p.previousPlanId(), Types.OTHER)
                .addValue("calculationRunId", p.calculationRunId(), Types.OTHER)
                .addValue("title", p.title())
                .addValue("targetValue", p.targetValue(), Types.NUMERIC)
                .addValue("attainedValue", p.attainedValue(), Types.NUMERIC)
                .addValue("observation", p.observation(), Types.VARCHAR)
                .addValue("status", p.status().name())
                .addValue("authorUserId", p.authorUserId(), Types.OTHER)
                .addValue("reviewerUserId", p.reviewerUserId(), Types.OTHER)
                .addValue("reviewedAt", p.reviewedAt() == null ? null : Timestamp.from(p.reviewedAt()), Types.TIMESTAMP)
                .addValue("reviewComments", p.reviewComments(), Types.VARCHAR)
                .addValue("aiGenerated", p.aiGenerated())
                .addValue("sourceMetrics", toJson(p.sourceMetrics()), Types.VARCHAR)
                .addValue("aiMetadata", toJson(p.aiMetadata()), Types.VARCHAR)
                .addValue("updatedBy", actorId, Types.OTHER);
    }

    private MapSqlParameterSource actionParams(ActionPlanAction a, UUID actorId) {
        return new MapSqlParameterSource()
                .addValue("id", a.id())
                .addValue("actionPlanId", a.actionPlanId())
                .addValue("sequenceNo", a.sequenceNo())
                .addValue("actionText", a.actionText())
                .addValue("ownerUserId", a.ownerUserId(), Types.OTHER)
                .addValue("dueDate", a.dueDate() == null ? null : Date.valueOf(a.dueDate()), Types.DATE)
                .addValue("status", a.status().name())
                .addValue("actionTaken", a.actionTaken(), Types.VARCHAR)
                .addValue("changeObserved", a.changeObserved(), Types.VARCHAR)
                .addValue("completedAt", a.completedAt() == null ? null : Timestamp.from(a.completedAt()), Types.TIMESTAMP)
                .addValue("updatedBy", actorId, Types.OTHER);
    }

    private ActionPlan mapPlan(ResultSet rs, int rowNum) throws SQLException {
        Timestamp reviewedAt = rs.getTimestamp("reviewed_at");
        return new ActionPlan(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getObject("course_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getObject("course_outcome_id", UUID.class),
                rs.getObject("program_outcome_id", UUID.class),
                rs.getObject("previous_plan_id", UUID.class),
                rs.getObject("calculation_run_id", UUID.class),
                rs.getString("title"),
                rs.getBigDecimal("target_value"),
                rs.getBigDecimal("attained_value"),
                rs.getBigDecimal("gap_value"),
                rs.getString("observation"),
                ActionPlanStatus.valueOf(rs.getString("status")),
                rs.getObject("author_user_id", UUID.class),
                rs.getObject("reviewer_user_id", UUID.class),
                reviewedAt == null ? null : reviewedAt.toInstant(),
                rs.getString("review_comments"),
                rs.getBoolean("ai_generated"),
                fromJson(rs.getString("source_metrics_text")),
                fromJson(rs.getString("ai_metadata_text")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private static ActionPlanAction mapAction(ResultSet rs, int rowNum) throws SQLException {
        Date dueDate = rs.getDate("due_date");
        Timestamp completedAt = rs.getTimestamp("completed_at");
        return new ActionPlanAction(
                rs.getObject("id", UUID.class),
                rs.getObject("action_plan_id", UUID.class),
                rs.getInt("sequence_no"),
                rs.getString("action_text"),
                rs.getObject("owner_user_id", UUID.class),
                dueDate == null ? null : dueDate.toLocalDate(),
                ActionItemStatus.valueOf(rs.getString("status")),
                rs.getString("action_taken"),
                rs.getString("change_observed"),
                completedAt == null ? null : completedAt.toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private String toJson(Map<String, Object> map) {
        if (map == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to serialize action plan JSON", e);
        }
    }

    private Map<String, Object> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            return Map.of("raw", json);
        }
    }
}
