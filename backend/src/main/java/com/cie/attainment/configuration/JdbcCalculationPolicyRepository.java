package com.cie.attainment.configuration;

import com.cie.attainment.common.persistence.SqlSort;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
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

/**
 * Explicit JDBC implementation over {@code calculation_policy_versions}.
 *
 * <p>JSONB fields ({@code summative_source}, {@code parameters}) are serialized explicitly with
 * {@link ObjectMapper} and cast to {@code jsonb}. Conditional SQL avoids binding untyped
 * {@code null} dates in PostgreSQL range comparisons.</p>
 */
@Repository
public class JdbcCalculationPolicyRepository implements CalculationPolicyRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private static final String COLUMNS =
            "id, institution_id, version_no, version_name, status,"
                    + " formative_weight, summative_weight, direct_weight, indirect_weight,"
                    + " target_student_score_pct, threshold_level_1, threshold_level_2,"
                    + " threshold_level_3, rounding_mode, rounding_decimals,"
                    + " missing_mark_rule, absent_mark_rule, withheld_mark_rule,"
                    + " exempt_mark_rule, summative_source::text AS summative_source_json,"
                    + " po_pso_combine_rule, co_average_blank_rule,"
                    + " parameters::text AS parameters_json,"
                    + " effective_from, effective_to, approved_by, approved_at, notes,"
                    + " created_at, updated_at";

    private static final String FROM =
            " FROM calculation_policy_versions"
                    + " WHERE institution_id = :institutionId AND deleted_at IS NULL";

    private static final Map<String, String> SORT_COLUMNS = Map.of(
            "id", "id",
            "versionNo", "version_no",
            "versionName", "version_name",
            "status", "status",
            "effectiveFrom", "effective_from",
            "createdAt", "created_at",
            "updatedAt", "updated_at");

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final RowMapper<CalculationPolicyVersion> rowMapper;

    public JdbcCalculationPolicyRepository(
            NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.rowMapper = this::mapRow;
    }

    @Override
    public Page<CalculationPolicyVersion> findPage(
            UUID institutionId, PolicyStatus status, Pageable pageable) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());

        String where = FROM;
        if (status != null) {
            where = where + " AND status = :status";
            parameters.addValue("status", status.name());
        }

        List<CalculationPolicyVersion> rows = jdbc.query(
                "SELECT " + COLUMNS + where + SqlSort.orderBy(pageable, SORT_COLUMNS)
                        + " LIMIT :limit OFFSET :offset",
                parameters,
                rowMapper);
        long total = Objects.requireNonNullElse(
                jdbc.queryForObject("SELECT count(*)" + where, parameters, Long.class), 0L);
        return new PageImpl<>(rows, pageable, total);
    }

    @Override
    public Optional<CalculationPolicyVersion> findById(UUID institutionId, UUID id) {
        List<CalculationPolicyVersion> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM + " AND id = :id",
                new MapSqlParameterSource("institutionId", institutionId).addValue("id", id),
                rowMapper);
        return rows.stream().findFirst();
    }

    @Override
    public Optional<CalculationPolicyVersion> findEffectiveApproved(
            UUID institutionId, LocalDate onDate) {
        List<CalculationPolicyVersion> rows = jdbc.query(
                "SELECT " + COLUMNS + FROM
                        + " AND status = 'APPROVED'"
                        + " AND effective_from <= CAST(:onDate AS date)"
                        + " AND (effective_to IS NULL OR effective_to > CAST(:onDate AS date))"
                        + " ORDER BY effective_from DESC, version_no DESC"
                        + " LIMIT 1",
                new MapSqlParameterSource("institutionId", institutionId)
                        .addValue("onDate", onDate),
                rowMapper);
        return rows.stream().findFirst();
    }

    @Override
    public int maxVersionNo(UUID institutionId) {
        Integer max = jdbc.queryForObject(
                "SELECT coalesce(max(version_no), 0) FROM calculation_policy_versions"
                        + " WHERE institution_id = :institutionId",
                new MapSqlParameterSource("institutionId", institutionId),
                Integer.class);
        return max == null ? 0 : max;
    }

    @Override
    public List<UUID> findOverlappingApprovedIds(
            UUID institutionId,
            UUID excludePolicyId,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("excludeId", excludePolicyId)
                .addValue("effectiveFrom", effectiveFrom);

        String endBoundary;
        if (effectiveTo == null) {
            endBoundary = "'infinity'::date";
        } else {
            endBoundary = "CAST(:effectiveTo AS date)";
            parameters.addValue("effectiveTo", effectiveTo);
        }

        String sql = "SELECT id FROM calculation_policy_versions"
                + " WHERE institution_id = :institutionId"
                + "   AND status = 'APPROVED'"
                + "   AND deleted_at IS NULL"
                + "   AND id <> :excludeId"
                + "   AND daterange(effective_from, COALESCE(effective_to, 'infinity'::date))"
                + "       && daterange(CAST(:effectiveFrom AS date), " + endBoundary + ")"
                + " ORDER BY effective_from ASC, id ASC";

        return jdbc.query(sql, parameters, (rs, rowNum) -> rs.getObject("id", UUID.class));
    }

    @Override
    public void insertDraft(CalculationPolicyVersion policy, UUID actorId) {
        jdbc.update(
                "INSERT INTO calculation_policy_versions ("
                        + " id, institution_id, version_no, version_name, status,"
                        + " formative_weight, summative_weight, direct_weight, indirect_weight,"
                        + " target_student_score_pct, threshold_level_1, threshold_level_2,"
                        + " threshold_level_3, rounding_mode, rounding_decimals,"
                        + " missing_mark_rule, absent_mark_rule, withheld_mark_rule,"
                        + " exempt_mark_rule, summative_source, po_pso_combine_rule,"
                        + " co_average_blank_rule, parameters, effective_from, effective_to,"
                        + " notes, updated_by)"
                        + " VALUES ("
                        + " :id, :institutionId, :versionNo, :versionName, 'DRAFT',"
                        + " :formativeWeight, :summativeWeight, :directWeight, :indirectWeight,"
                        + " :targetStudentScorePct, :thresholdLevel1, :thresholdLevel2,"
                        + " :thresholdLevel3, :roundingMode, :roundingDecimals,"
                        + " :missingMarkRule, :absentMarkRule, :withheldMarkRule,"
                        + " :exemptMarkRule, CAST(:summativeSource AS jsonb), :poPsoCombineRule,"
                        + " :coAverageBlankRule, CAST(:parameters AS jsonb),"
                        + " :effectiveFrom, :effectiveTo, :notes, :updatedBy)",
                policyParameters(policy, actorId));
    }

    @Override
    public void updateDraft(CalculationPolicyVersion policy, UUID actorId) {
        jdbc.update(
                "UPDATE calculation_policy_versions SET"
                        + " version_name = :versionName,"
                        + " formative_weight = :formativeWeight,"
                        + " summative_weight = :summativeWeight,"
                        + " direct_weight = :directWeight,"
                        + " indirect_weight = :indirectWeight,"
                        + " target_student_score_pct = :targetStudentScorePct,"
                        + " threshold_level_1 = :thresholdLevel1,"
                        + " threshold_level_2 = :thresholdLevel2,"
                        + " threshold_level_3 = :thresholdLevel3,"
                        + " rounding_mode = :roundingMode,"
                        + " rounding_decimals = :roundingDecimals,"
                        + " missing_mark_rule = :missingMarkRule,"
                        + " absent_mark_rule = :absentMarkRule,"
                        + " withheld_mark_rule = :withheldMarkRule,"
                        + " exempt_mark_rule = :exemptMarkRule,"
                        + " summative_source = CAST(:summativeSource AS jsonb),"
                        + " po_pso_combine_rule = :poPsoCombineRule,"
                        + " co_average_blank_rule = :coAverageBlankRule,"
                        + " parameters = CAST(:parameters AS jsonb),"
                        + " effective_from = :effectiveFrom,"
                        + " effective_to = :effectiveTo,"
                        + " notes = :notes,"
                        + " updated_by = :updatedBy"
                        + " WHERE institution_id = :institutionId"
                        + "   AND id = :id"
                        + "   AND status = 'DRAFT'"
                        + "   AND deleted_at IS NULL",
                policyParameters(policy, actorId));
    }

    @Override
    public void approve(UUID institutionId, UUID id, UUID approvedBy, Instant approvedAt) {
        jdbc.update(
                "UPDATE calculation_policy_versions SET"
                        + " status = 'APPROVED',"
                        + " approved_by = :approvedBy,"
                        + " approved_at = :approvedAt,"
                        + " updated_by = :approvedBy"
                        + " WHERE institution_id = :institutionId"
                        + "   AND id = :id"
                        + "   AND status = 'DRAFT'"
                        + "   AND deleted_at IS NULL",
                new MapSqlParameterSource()
                        .addValue("institutionId", institutionId)
                        .addValue("id", id)
                        .addValue("approvedBy", approvedBy)
                        .addValue("approvedAt", Timestamp.from(approvedAt)));
    }

    @Override
    public void retire(
            UUID institutionId, UUID id, LocalDate effectiveTo, String notes, UUID actorId) {

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("institutionId", institutionId)
                .addValue("id", id)
                .addValue("updatedBy", actorId);

        StringBuilder sql = new StringBuilder(
                "UPDATE calculation_policy_versions SET status = 'RETIRED', updated_by = :updatedBy");
        if (effectiveTo != null) {
            sql.append(", effective_to = :effectiveTo");
            parameters.addValue("effectiveTo", effectiveTo);
        }
        if (notes != null) {
            sql.append(", notes = :notes");
            parameters.addValue("notes", notes);
        }
        sql.append(" WHERE institution_id = :institutionId"
                + " AND id = :id AND status = 'APPROVED' AND deleted_at IS NULL");

        jdbc.update(sql.toString(), parameters);
    }

    private MapSqlParameterSource policyParameters(CalculationPolicyVersion policy, UUID actorId) {
        return new MapSqlParameterSource()
                .addValue("id", policy.id())
                .addValue("institutionId", policy.institutionId())
                .addValue("versionNo", policy.versionNo())
                .addValue("versionName", policy.versionName())
                .addValue("formativeWeight", policy.formativeWeight())
                .addValue("summativeWeight", policy.summativeWeight())
                .addValue("directWeight", policy.directWeight())
                .addValue("indirectWeight", policy.indirectWeight())
                .addValue("targetStudentScorePct", policy.targetStudentScorePct())
                .addValue("thresholdLevel1", policy.thresholdLevel1())
                .addValue("thresholdLevel2", policy.thresholdLevel2())
                .addValue("thresholdLevel3", policy.thresholdLevel3())
                .addValue("roundingMode", policy.roundingMode().name())
                .addValue("roundingDecimals", policy.roundingDecimals())
                .addValue("missingMarkRule", policy.missingMarkRule().name())
                .addValue("absentMarkRule", policy.absentMarkRule().name())
                .addValue("withheldMarkRule", policy.withheldMarkRule().name())
                .addValue("exemptMarkRule", policy.exemptMarkRule().name())
                .addValue("summativeSource", toJson(policy.summativeSource()))
                .addValue("poPsoCombineRule", policy.poPsoCombineRule().name())
                .addValue("coAverageBlankRule", policy.coAverageBlankRule().name())
                .addValue("parameters", toJson(policy.parameters()))
                .addValue("effectiveFrom", policy.effectiveFrom())
                .addValue("effectiveTo", policy.effectiveTo())
                .addValue("notes", policy.notes())
                .addValue("updatedBy", actorId);
    }

    private CalculationPolicyVersion mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp approvedAt = rs.getTimestamp("approved_at");
        return new CalculationPolicyVersion(
                rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class),
                rs.getInt("version_no"),
                rs.getString("version_name"),
                PolicyStatus.valueOf(rs.getString("status")),
                rs.getBigDecimal("formative_weight"),
                rs.getBigDecimal("summative_weight"),
                rs.getBigDecimal("direct_weight"),
                rs.getBigDecimal("indirect_weight"),
                rs.getBigDecimal("target_student_score_pct"),
                rs.getBigDecimal("threshold_level_1"),
                rs.getBigDecimal("threshold_level_2"),
                rs.getBigDecimal("threshold_level_3"),
                PolicyRoundingMode.valueOf(rs.getString("rounding_mode")),
                rs.getInt("rounding_decimals"),
                MarkInclusionRule.valueOf(rs.getString("missing_mark_rule")),
                MarkInclusionRule.valueOf(rs.getString("absent_mark_rule")),
                MarkInclusionRule.valueOf(rs.getString("withheld_mark_rule")),
                MarkInclusionRule.valueOf(rs.getString("exempt_mark_rule")),
                fromJson(rs.getString("summative_source_json")),
                PoPsoCombineRule.valueOf(rs.getString("po_pso_combine_rule")),
                CoAverageBlankRule.valueOf(rs.getString("co_average_blank_rule")),
                fromJson(rs.getString("parameters_json")),
                rs.getObject("effective_from", LocalDate.class),
                rs.getObject("effective_to", LocalDate.class),
                rs.getObject("approved_by", UUID.class),
                approvedAt == null ? null : approvedAt.toInstant(),
                rs.getString("notes"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private String toJson(Map<String, Object> value) {
        try {
            return objectMapper.writeValueAsString(value == null ? Map.of() : value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize policy JSON field", exception);
        }
    }

    private Map<String, Object> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(json, MAP_TYPE);
            return parsed == null ? Map.of() : Collections.unmodifiableMap(parsed);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to parse policy JSON field", exception);
        }
    }
}
