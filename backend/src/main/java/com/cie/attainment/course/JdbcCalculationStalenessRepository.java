package com.cie.attainment.course;

import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Explicit JDBC implementation marking {@code calculation_runs} stale (`V13__calculation_runs.sql`). */
@Repository
public class JdbcCalculationStalenessRepository implements CalculationStalenessRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcCalculationStalenessRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int markCourseRunsStale(UUID courseId, UUID actorId) {
        return jdbc.update(
                "UPDATE calculation_runs"
                        + " SET status = 'STALE',"
                        + "     is_current = false,"
                        + "     updated_at = now(),"
                        + "     updated_by = :actorId"
                        + " WHERE course_id = :courseId"
                        + "   AND status = 'SUCCEEDED'",
                new MapSqlParameterSource()
                        .addValue("courseId", courseId)
                        .addValue("actorId", actorId));
    }
}
