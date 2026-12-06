-- V6: versioned calculation policy and CO mappings (Member 2)
-- Rule for every table here: history is never overwritten. A change = a new row (new version);
-- the old row is only closed (superseded_at / effective_to / status).

CREATE TABLE calculation_policy_versions (
    id                       uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id           uuid NOT NULL REFERENCES institutions (id),
    version_no               integer NOT NULL,
    version_name             text NOT NULL,
    status                   text NOT NULL DEFAULT 'DRAFT',
    -- weights (percent). Workbook values: 50/50 and 90/10
    formative_weight         numeric(5,2) NOT NULL DEFAULT 50,
    summative_weight         numeric(5,2) NOT NULL DEFAULT 50,
    direct_weight            numeric(5,2) NOT NULL DEFAULT 90,
    indirect_weight          numeric(5,2) NOT NULL DEFAULT 10,
    -- targets and thresholds (percent). Workbook values: 60 and 50/60/70
    target_student_score_pct numeric(5,2) NOT NULL DEFAULT 60,
    threshold_level_1        numeric(5,2) NOT NULL DEFAULT 50,   -- below this => level 0
    threshold_level_2        numeric(5,2) NOT NULL DEFAULT 60,
    threshold_level_3        numeric(5,2) NOT NULL DEFAULT 70,
    -- rounding (Excel ROUNDUP behaviour by default)
    rounding_mode            text NOT NULL DEFAULT 'ROUNDUP',
    rounding_decimals        smallint NOT NULL DEFAULT 2,
    -- open decisions kept as configuration, not code (docs/OPEN_ITEMS.md)
    missing_mark_rule        text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    absent_mark_rule         text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    withheld_mark_rule       text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    exempt_mark_rule         text NOT NULL DEFAULT 'EXCLUDE_FROM_DENOMINATOR',
    summative_source         jsonb NOT NULL DEFAULT '{"source":"CIE_I_SEE","max_marks":50}'::jsonb,
    po_pso_combine_rule      text NOT NULL DEFAULT 'SEPARATE',
    co_average_blank_rule    text NOT NULL DEFAULT 'EXCLUDE_BLANK',
    parameters               jsonb NOT NULL DEFAULT '{}'::jsonb,
    effective_from           date NOT NULL,
    effective_to             date,
    approved_by              uuid REFERENCES users (id),
    approved_at              timestamptz,
    notes                    text,
    created_at               timestamptz NOT NULL DEFAULT now(),
    updated_at               timestamptz NOT NULL DEFAULT now(),
    updated_by               uuid,
    deleted_at               timestamptz,
    CONSTRAINT ck_policy_status     CHECK (status IN ('DRAFT','APPROVED','RETIRED')),
    CONSTRAINT ck_policy_weights    CHECK (formative_weight >= 0 AND summative_weight >= 0 AND direct_weight >= 0 AND indirect_weight >= 0
                                           AND formative_weight + summative_weight = 100 AND direct_weight + indirect_weight = 100),
    CONSTRAINT ck_policy_target     CHECK (target_student_score_pct BETWEEN 0 AND 100),
    CONSTRAINT ck_policy_thresholds CHECK (threshold_level_1 BETWEEN 0 AND 100 AND threshold_level_1 <= threshold_level_2
                                           AND threshold_level_2 <= threshold_level_3 AND threshold_level_3 <= 100),
    CONSTRAINT ck_policy_rounding   CHECK (rounding_mode IN ('ROUNDUP','ROUND_HALF_UP','ROUND_HALF_EVEN','TRUNCATE')
                                           AND rounding_decimals BETWEEN 0 AND 6),
    CONSTRAINT ck_policy_mark_rules CHECK (
        missing_mark_rule  IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO') AND
        absent_mark_rule   IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO') AND
        withheld_mark_rule IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO') AND
        exempt_mark_rule   IN ('EXCLUDE_FROM_DENOMINATOR','COUNT_AS_ZERO')),
    CONSTRAINT ck_policy_po_combine CHECK (po_pso_combine_rule IN ('SEPARATE','COMBINED_WEIGHTED')),
    CONSTRAINT ck_policy_co_average CHECK (co_average_blank_rule IN ('EXCLUDE_BLANK','COUNT_AS_ZERO')),
    CONSTRAINT ck_policy_dates      CHECK (effective_to IS NULL OR effective_to > effective_from),
    CONSTRAINT ck_policy_approval   CHECK (status = 'DRAFT' OR (approved_by IS NOT NULL AND approved_at IS NOT NULL)),
    CONSTRAINT uq_policy_version UNIQUE (institution_id, version_no),
    -- approved policies of one institution never overlap in time
    CONSTRAINT ex_policy_no_overlap EXCLUDE USING gist (
        institution_id WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date)) WITH &&
    ) WHERE (status = 'APPROVED' AND deleted_at IS NULL)
);
SELECT register_table('calculation_policy_versions');

-- A DRAFT can be edited freely. Once APPROVED the numbers are frozen; only closing it is allowed.
CREATE OR REPLACE FUNCTION protect_approved_policy() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_mutable text[] := ARRAY['updated_at','updated_by','effective_to','status','notes','deleted_at'];
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'calculation_policy_versions rows cannot be deleted; retire the version instead'
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF OLD.status IN ('APPROVED','RETIRED') THEN
        IF (to_jsonb(NEW) - v_mutable) IS DISTINCT FROM (to_jsonb(OLD) - v_mutable) THEN
            RAISE EXCEPTION 'approved policy version % is frozen: create a new version', OLD.version_no
                USING ERRCODE = 'integrity_constraint_violation';
        END IF;
        IF NEW.status = 'DRAFT' THEN
            RAISE EXCEPTION 'an approved policy version cannot go back to DRAFT'
                USING ERRCODE = 'integrity_constraint_violation';
        END IF;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_policy_protect BEFORE UPDATE OR DELETE ON calculation_policy_versions
    FOR EACH ROW EXECUTE FUNCTION protect_approved_policy();

-- Question -> CO mapping with version history.
-- Edit = insert a new row (version_no + 1, supersedes_id = old row) and close the old row.
CREATE TABLE question_co_mapping (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id        uuid NOT NULL REFERENCES assessment_questions (id),
    course_outcome_id  uuid NOT NULL REFERENCES course_outcomes (id),
    mapping_weight     numeric(6,3) NOT NULL DEFAULT 1.000,
    version_no         integer NOT NULL DEFAULT 1,
    supersedes_id      uuid REFERENCES question_co_mapping (id),
    effective_from     timestamptz NOT NULL DEFAULT now(),
    superseded_at      timestamptz,
    change_reason      text,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    updated_by         uuid,
    CONSTRAINT ck_qcm_weight  CHECK (mapping_weight > 0),
    CONSTRAINT ck_qcm_version CHECK (version_no >= 1),
    CONSTRAINT ck_qcm_closed  CHECK (superseded_at IS NULL OR superseded_at >= effective_from)
);
-- exactly one current mapping per question + CO; every version number used once
CREATE UNIQUE INDEX uq_qcm_current ON question_co_mapping (question_id, course_outcome_id) WHERE superseded_at IS NULL;
CREATE UNIQUE INDEX uq_qcm_version ON question_co_mapping (question_id, course_outcome_id, version_no);
CREATE INDEX ix_qcm_co ON question_co_mapping (course_outcome_id) WHERE superseded_at IS NULL;
SELECT register_table('question_co_mapping');
SELECT make_append_only('question_co_mapping', 'superseded_at');

-- CO -> PO / PSO mapping, strength 0-3, versioned the same way.
CREATE TABLE co_po_mappings (
    id                          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    course_outcome_id           uuid NOT NULL REFERENCES course_outcomes (id),
    program_outcome_id          uuid REFERENCES program_outcomes (id),
    program_specific_outcome_id uuid REFERENCES program_specific_outcomes (id),
    strength                    smallint NOT NULL,
    version_no                  integer NOT NULL DEFAULT 1,
    supersedes_id               uuid REFERENCES co_po_mappings (id),
    effective_from              timestamptz NOT NULL DEFAULT now(),
    superseded_at               timestamptz,
    change_reason               text,
    created_at                  timestamptz NOT NULL DEFAULT now(),
    updated_at                  timestamptz NOT NULL DEFAULT now(),
    updated_by                  uuid,
    CONSTRAINT ck_cpm_strength CHECK (strength BETWEEN 0 AND 3),
    CONSTRAINT ck_cpm_target   CHECK ((program_outcome_id IS NULL) <> (program_specific_outcome_id IS NULL)),  -- exactly one of PO / PSO
    CONSTRAINT ck_cpm_version  CHECK (version_no >= 1),
    CONSTRAINT ck_cpm_closed   CHECK (superseded_at IS NULL OR superseded_at >= effective_from)
);
CREATE UNIQUE INDEX uq_cpm_current ON co_po_mappings
    (course_outcome_id, COALESCE(program_outcome_id, program_specific_outcome_id)) WHERE superseded_at IS NULL;
CREATE UNIQUE INDEX uq_cpm_version ON co_po_mappings
    (course_outcome_id, COALESCE(program_outcome_id, program_specific_outcome_id), version_no);
CREATE INDEX ix_cpm_co ON co_po_mappings (course_outcome_id) WHERE superseded_at IS NULL;
SELECT register_table('co_po_mappings');
SELECT make_append_only('co_po_mappings', 'superseded_at');

-- Convenience: replace a mapping with a new version in one call (closes the old row, inserts the new one).
CREATE OR REPLACE FUNCTION new_question_co_version(p_question uuid, p_co uuid, p_weight numeric, p_reason text DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql AS $$
DECLARE
    v_old question_co_mapping%ROWTYPE;
    v_new uuid;
BEGIN
    SELECT * INTO v_old FROM question_co_mapping
     WHERE question_id = p_question AND course_outcome_id = p_co AND superseded_at IS NULL FOR UPDATE;
    IF FOUND THEN
        UPDATE question_co_mapping SET superseded_at = now() WHERE id = v_old.id;
    END IF;
    INSERT INTO question_co_mapping (question_id, course_outcome_id, mapping_weight, version_no, supersedes_id, change_reason)
    VALUES (p_question, p_co, p_weight, COALESCE(v_old.version_no, 0) + 1, v_old.id, p_reason)
    RETURNING id INTO v_new;
    RETURN v_new;
END $$;

CREATE OR REPLACE FUNCTION new_co_po_version(p_co uuid, p_po uuid, p_pso uuid, p_strength smallint, p_reason text DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql AS $$
DECLARE
    v_old co_po_mappings%ROWTYPE;
    v_new uuid;
BEGIN
    SELECT * INTO v_old FROM co_po_mappings
     WHERE course_outcome_id = p_co
       AND COALESCE(program_outcome_id, program_specific_outcome_id) = COALESCE(p_po, p_pso)
       AND superseded_at IS NULL FOR UPDATE;
    IF FOUND THEN
        UPDATE co_po_mappings SET superseded_at = now() WHERE id = v_old.id;
    END IF;
    INSERT INTO co_po_mappings (course_outcome_id, program_outcome_id, program_specific_outcome_id, strength, version_no, supersedes_id, change_reason)
    VALUES (p_co, p_po, p_pso, p_strength, COALESCE(v_old.version_no, 0) + 1, v_old.id, p_reason)
    RETURNING id INTO v_new;
    RETURN v_new;
END $$;

SELECT attach_row_audit('calculation_policy_versions');
SELECT attach_row_audit('question_co_mapping');
SELECT attach_row_audit('co_po_mappings');
