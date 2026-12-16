-- V17: asynchronous report export jobs (docs/09 section 12.2, docs/10 section 6.6).

CREATE TABLE export_jobs (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id     uuid NOT NULL REFERENCES institutions (id),
    course_id          uuid REFERENCES courses (id),
    report_snapshot_id uuid REFERENCES report_snapshots (id),
    requested_by       uuid REFERENCES users (id),
    report_type        text NOT NULL,
    scope_type         text NOT NULL DEFAULT 'COURSE',
    format             text NOT NULL,
    status             text NOT NULL DEFAULT 'QUEUED',
    progress           smallint NOT NULL DEFAULT 0,
    idempotency_key    text,
    file_name          text,
    storage_key        text,
    file_hash          text,
    expires_at         timestamptz,
    error_code         text,
    error_message      text,
    started_at         timestamptz,
    completed_at       timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    CONSTRAINT ck_export_jobs_type CHECK (report_type IN
        ('INDIVIDUAL_STUDENT','ASSESSMENT_MARK_SHEET','CIE_SUMMARY','CO_ATTAINMENT_MATRIX','CO_ATTAINMENT_SUMMARY',
         'PO_PSO_ATTAINMENT','SURVEY_SUMMARY','ACTION_PLAN','COURSE_OVERVIEW','OTHER')),
    CONSTRAINT ck_export_jobs_scope CHECK (scope_type IN ('COURSE','ASSESSMENT','STUDENT','DEPARTMENT')),
    CONSTRAINT ck_export_jobs_format CHECK (format IN ('XLSX','CSV')),
    CONSTRAINT ck_export_jobs_status CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','FAILED','CANCELLED')),
    CONSTRAINT ck_export_jobs_progress CHECK (progress BETWEEN 0 AND 100),
    CONSTRAINT ck_export_jobs_done CHECK (completed_at IS NULL OR (started_at IS NOT NULL AND completed_at >= started_at))
);

CREATE UNIQUE INDEX uq_export_jobs_idem ON export_jobs (institution_id, idempotency_key) WHERE idempotency_key IS NOT NULL;
CREATE INDEX ix_export_jobs_status ON export_jobs (institution_id, status, created_at DESC);
CREATE INDEX ix_export_jobs_course ON export_jobs (course_id) WHERE course_id IS NOT NULL;
CREATE INDEX ix_export_jobs_snapshot ON export_jobs (report_snapshot_id) WHERE report_snapshot_id IS NOT NULL;
CREATE INDEX ix_export_jobs_requested_by ON export_jobs (requested_by) WHERE requested_by IS NOT NULL;
SELECT register_table('export_jobs');
