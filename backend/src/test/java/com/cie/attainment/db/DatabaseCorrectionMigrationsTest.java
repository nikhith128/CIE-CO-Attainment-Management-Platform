package com.cie.attainment.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Guards the intent of the forward-only database corrections. These tests run without a database;
 * the actual DDL execution is covered by {@code PostgresFlywayAndLifecycleIT} when a PostgreSQL
 * instance is available.
 */
class DatabaseCorrectionMigrationsTest {

    @Test
    void v13CreatesCalculationRunsAndLinksExistingResultTables() throws IOException {
        String sql = migration("V13__calculation_runs.sql");

        assertThat(sql).contains("CREATE TABLE calculation_runs");
        assertThat(sql).contains("uq_run_current");
        assertThat(sql).contains("REFERENCES calculation_runs (id)");
        assertThat(sql).contains("fk_scr_run");
        assertThat(sql).contains("fk_cca_run");
        assertThat(sql).contains("fk_ppr_run");
        assertThat(sql).contains("fk_action_plans_run");
        assertThat(sql).contains("fk_report_snapshots_run");
        assertThat(sql).contains("ON DELETE RESTRICT NOT VALID");
        assertThat(sql).contains("protect_finished_run");
    }

    @Test
    void v14FixesTheAuditedConstraintsAndIndexes() throws IOException {
        String sql = migration("V14__constraint_and_index_corrections.sql");

        assertThat(sql).contains("threshold_level_1 < threshold_level_2");
        assertThat(sql).contains("rounding_mode = 'ROUNDUP'");
        assertThat(sql).contains("selection_rule <> 'BEST_OF' OR pick_count IS NOT NULL");
        assertThat(sql).contains("rating_value BETWEEN 0 AND 4");
        assertThat(sql).contains("'MARKS_UPDATED'");
        assertThat(sql).contains("'POLICY_ACTIVATED'");
        assertThat(sql).contains("basis IN ('DIRECT', 'INDIRECT')");
        assertThat(sql).contains("revoked_at IS NULL");
        assertThat(sql).contains("uq_cca_run");
        assertThat(sql).contains("ix_audit_institution");
        assertThat(sql).contains("IS DISTINCT FROM 'number'");
        assertThat(sql).doesNotContain("COALESCE(m.obtained_marks, 0)");
    }

    @Test
    void v15CreatesPasswordResetTokensTableWithUniqueHashIndex() throws IOException {
        String sql = migration("V15__password_reset_tokens.sql");

        assertThat(sql).contains("CREATE TABLE password_reset_tokens");
        assertThat(sql).contains("uq_password_reset_tokens_hash");
        assertThat(sql).contains("ck_password_reset_tokens_expiry");
        assertThat(sql).contains("register_table('password_reset_tokens')");
    }

    @Test
    void v16CreatesNotificationsTableWithDedupeIndex() throws IOException {
        String sql = migration("V16__notifications.sql");

        assertThat(sql).contains("CREATE TABLE notifications");
        assertThat(sql).contains("ix_notifications_user");
        assertThat(sql).contains("uq_notifications_dedupe");
        assertThat(sql).contains("register_table('notifications')");
    }

    @Test
    void v17CreatesExportJobsTableWithIdempotencyIndex() throws IOException {
        String sql = migration("V17__export_jobs.sql");

        assertThat(sql).contains("CREATE TABLE export_jobs");
        assertThat(sql).contains("uq_export_jobs_idem");
        assertThat(sql).contains("ck_export_jobs_format");
        assertThat(sql).contains("register_table('export_jobs')");
    }

    @Test
    void v18CreatesCourseAssessmentSchemesStudentCieResultsAndPdfFormat() throws IOException {
        String sql = migration("V18__cie_schemes_and_pdf.sql");

        assertThat(sql).contains("CREATE TABLE course_assessment_schemes");
        assertThat(sql).contains("CREATE TABLE student_cie_results");
        assertThat(sql).contains("'PDF'");
        assertThat(sql).contains("COUNT_AS_ZERO");
        assertThat(sql).contains("make_append_only('student_cie_results')");
    }

    private static String migration(String name) throws IOException {
        try (InputStream in = DatabaseCorrectionMigrationsTest.class
                .getResourceAsStream("/db/migration/" + name)) {
            assertThat(in).as("migration %s on the test classpath", name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
