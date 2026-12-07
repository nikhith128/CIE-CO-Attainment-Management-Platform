-- V13: calculation_runs, the immutable calculation-run header (docs/09 section 9.2).
--
-- Why this exists as a forward migration:
--   V7 and V8 already store calculation_run_id values, but the referenced table was never
--   created and no foreign key was possible. Result rows must be traceable to an immutable run
--   (AGENTS.md section 11); this migration adds that table without editing any applied migration.
--
-- Foreign keys from the existing result/snapshot tables are added NOT VALID so a database that
-- already contains result rows is not blocked from upgrading. The constraints are enforced for
-- every new row; run VALIDATE CONSTRAINT once historical rows have been reconciled.

CREATE TABLE calculation_runs (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    course_id         uuid NOT NULL REFERENCES courses (id),
    policy_version_id uuid NOT NULL REFERENCES calculation_policy_versions (id) ON DELETE RESTRICT,
    run_type          text NOT NULL DEFAULT 'FULL',
    status            text NOT NULL DEFAULT 'QUEUED',
    is_current        boolean NOT NULL DEFAULT false,
    input_hash        varchar(64) NOT NULL,               -- SHA-256 of marks, mappings, attendance, survey, policy
    supersedes_run_id uuid REFERENCES calculation_runs (id),
    triggered_by      uuid REFERENCES users (id),          -- NULL for scheduled/system runs
    trigger_reason    text NOT NULL DEFAULT 'MANUAL',
    student_count     integer,
    error_code        varchar(60),
    error_message     text,
    started_at        timestamptz,
    completed_at      timestamptz,
    trace_json        jsonb,
    created_at        timestamptz NOT NULL DEFAULT now(),
    updated_at        timestamptz NOT NULL DEFAULT now(),
    updated_by        uuid,
    CONSTRAINT ck_calculation_runs_type CHECK (run_type IN ('FULL', 'CO_ONLY', 'PO_ONLY', 'RECALCULATION')),
    CONSTRAINT ck_calculation_runs_status CHECK (status IN ('QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'STALE', 'SUPERSEDED')),
    CONSTRAINT ck_calculation_runs_reason CHECK (trigger_reason IN
        ('MANUAL', 'MARKS_CHANGED', 'MAPPING_CHANGED', 'POLICY_CHANGED', 'SURVEY_CLOSED', 'IMPORT')),
    CONSTRAINT ck_calculation_runs_hash   CHECK (input_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_calculation_runs_count  CHECK (student_count IS NULL OR student_count >= 0),
    CONSTRAINT ck_calculation_runs_times  CHECK (completed_at IS NULL OR (started_at IS NOT NULL AND completed_at >= started_at)),
    -- only a successful run may be marked current (partial unique below enforces "only one")
    CONSTRAINT ck_calculation_runs_current CHECK (NOT is_current OR status = 'SUCCEEDED'),
    CONSTRAINT ck_calculation_runs_supersedes CHECK (supersedes_run_id IS NULL OR supersedes_run_id <> id)
);

-- Only one current successful run per course (docs/09 section 9.2).
CREATE UNIQUE INDEX uq_run_current ON calculation_runs (course_id)
    WHERE is_current AND status = 'SUCCEEDED';
CREATE INDEX ix_runs_course ON calculation_runs (course_id, created_at DESC);
CREATE INDEX ix_runs_status ON calculation_runs (status);
CREATE INDEX ix_runs_policy ON calculation_runs (policy_version_id);
CREATE INDEX ix_runs_supersedes ON calculation_runs (supersedes_run_id) WHERE supersedes_run_id IS NOT NULL;
CREATE INDEX ix_runs_triggered_by ON calculation_runs (triggered_by) WHERE triggered_by IS NOT NULL;

SELECT register_table('calculation_runs');

-- Runs are immutable once finished: only the workflow/status columns and diagnostics may change.
-- Recalculating inserts a new run; it never rewrites a completed one.
CREATE OR REPLACE FUNCTION protect_finished_run() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_mutable text[] := ARRAY['status','is_current','completed_at','error_code','error_message',
                              'trace_json','updated_at','updated_by'];
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'calculation_runs history cannot be deleted; keep the run and supersede it'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF OLD.status IN ('SUCCEEDED','FAILED','STALE','SUPERSEDED')
       AND (to_jsonb(NEW) - v_mutable) IS DISTINCT FROM (to_jsonb(OLD) - v_mutable) THEN
        RAISE EXCEPTION 'calculation run % is finished: create a new run instead of editing it', OLD.id
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF OLD.status IN ('SUCCEEDED','FAILED','STALE','SUPERSEDED')
       AND NEW.status NOT IN ('SUCCEEDED','FAILED','STALE','SUPERSEDED') THEN
        RAISE EXCEPTION 'finished calculation run % cannot go back to %', OLD.id, NEW.status
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_calculation_runs_protect BEFORE UPDATE OR DELETE ON calculation_runs
    FOR EACH ROW EXECUTE FUNCTION protect_finished_run();

-- Link the result and snapshot rows that already carried a bare calculation_run_id.
-- RESTRICT (not CASCADE and not SET NULL) everywhere: deleting a run must never remove or
-- anonymise the evidence it produced. The protect trigger below already forbids deleting a run.
ALTER TABLE student_co_results
    ADD CONSTRAINT fk_scr_run FOREIGN KEY (calculation_run_id)
    REFERENCES calculation_runs (id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE course_co_attainment
    ADD CONSTRAINT fk_cca_run FOREIGN KEY (calculation_run_id)
    REFERENCES calculation_runs (id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE po_pso_results
    ADD CONSTRAINT fk_ppr_run FOREIGN KEY (calculation_run_id)
    REFERENCES calculation_runs (id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE action_plans
    ADD CONSTRAINT fk_action_plans_run FOREIGN KEY (calculation_run_id)
    REFERENCES calculation_runs (id) ON DELETE RESTRICT NOT VALID;

ALTER TABLE report_snapshots
    ADD CONSTRAINT fk_report_snapshots_run FOREIGN KEY (calculation_run_id)
    REFERENCES calculation_runs (id) ON DELETE RESTRICT NOT VALID;
