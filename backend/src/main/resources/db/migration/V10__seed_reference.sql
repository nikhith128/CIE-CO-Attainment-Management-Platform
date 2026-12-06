-- V10: seed data that every environment needs: roles, default assessment templates (CIE-I/II/III,
-- assignment, SEE), default course-end survey with rating labels, and a bootstrap function that
-- gives a new institution its starting configuration. No student data.

INSERT INTO roles (name, description) VALUES
    ('SYSTEM_ADMIN',  'Manages institution, departments, academic years, users, role grants, global settings, templates and backups'),
    ('HOD_REVIEWER',  'Views department and course dashboards; reviews and approves reports and action plans'),
    ('COURSE_FACULTY','Manages assigned courses: assessments, marks, CO mapping, calculations, reports and action plans'),
    ('STUDENT',       'Views own published marks and reports; submits surveys');

-- ------------------------------------------------------------------ default assessment templates
-- Question marks are ILLUSTRATIVE (the blueprint gives the totals 50 / 25 / 25 and the grouping, not the
-- per-question marks). Replace them with the workbook values; the grouping rules are the real ones.
INSERT INTO assessment_config (institution_id, config_name, assessment_type, assessment_category, version_no, max_marks, structure, effective_from) VALUES
(NULL, 'CIE-I standard', 'CIE_I', 'FORMATIVE', 1, 50, $j$
 {"illustrative_marks": true,
  "note": "Questions 1a-4c in four three-part options; per group the higher option sum counts; the two group winners are added.",
  "groups": [
   {"group_no":1,"name":"Group 1","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q1","questions":[{"label":"1a","max":8},{"label":"1b","max":8},{"label":"1c","max":9}]},
     {"key":"Q2","questions":[{"label":"2a","max":8},{"label":"2b","max":8},{"label":"2c","max":9}]}]},
   {"group_no":2,"name":"Group 2","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q3","questions":[{"label":"3a","max":8},{"label":"3b","max":8},{"label":"3c","max":9}]},
     {"key":"Q4","questions":[{"label":"4a","max":8},{"label":"4b","max":8},{"label":"4c","max":9}]}]}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'CIE-II standard', 'CIE_II', 'FORMATIVE', 1, 25, $j$
 {"illustrative_marks": true,
  "note": "Group 1: columns D:E vs G:H. Group 2: J:K vs M:O. Total is the sum of the two group maxima.",
  "groups": [
   {"group_no":1,"name":"Group 1","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q1","questions":[{"label":"1a","max":6},{"label":"1b","max":6.5}]},
     {"key":"Q2","questions":[{"label":"2a","max":6},{"label":"2b","max":6.5}]}]},
   {"group_no":2,"name":"Group 2","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q3","questions":[{"label":"3a","max":6},{"label":"3b","max":6.5}]},
     {"key":"Q4","questions":[{"label":"4a","max":4},{"label":"4b","max":4},{"label":"4c","max":4.5}]}]}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'CIE-III standard', 'CIE_III', 'FORMATIVE', 1, 25, $j$
 {"illustrative_marks": true,
  "note": "Questions 1a-4b. Group 1: D:E vs F:G. Group 2: H:I vs J:K. Total is the sum of the two group maxima.",
  "groups": [
   {"group_no":1,"name":"Group 1","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q1","questions":[{"label":"1a","max":6},{"label":"1b","max":6.5}]},
     {"key":"Q2","questions":[{"label":"2a","max":6},{"label":"2b","max":6.5}]}]},
   {"group_no":2,"name":"Group 2","rule":"BEST_OF","pick":1,"options":[
     {"key":"Q3","questions":[{"label":"3a","max":6},{"label":"3b","max":6.5}]},
     {"key":"Q4","questions":[{"label":"4a","max":6},{"label":"4b","max":6.5}]}]}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'Assignment standard', 'ASSIGNMENT', 'FORMATIVE', 1, 10, $j$
 {"note": "One assignment component (A1..A5 are separate assessments under a parent). Single mapped question.",
  "groups": [], "ungrouped": [{"label":"A","max":10}]}
 $j$::jsonb, DATE '2000-01-01'),
(NULL, 'SEE summative standard', 'SEE', 'SUMMATIVE', 1, 50, $j$
 {"note": "Summative source per the workbook: CIE-I SEE score, max 50. Source and max are configurable (open item).",
  "groups": [], "ungrouped": [{"label":"SEE","max":50}]}
 $j$::jsonb, DATE '2000-01-01');

-- ------------------------------------------------------------------ default survey
WITH t AS (
    INSERT INTO survey_templates (institution_id, name, description, status, anonymity_mode, rating_scale, is_default)
    VALUES (NULL, 'Course End Survey (default)',
            'Six rating questions on a 0-4 scale. Question 6 counts only ratings 2-4, which reproduces the workbook; confirm this rule with the academic owner.',
            'PUBLISHED', 'NAMED',
            '[{"value":0,"label":"Zero (No Ability)"},
              {"value":1,"label":"One (Some Ability)"},
              {"value":2,"label":"Two (Adequate Ability)"},
              {"value":3,"label":"Three (More than Adequate Ability)"},
              {"value":4,"label":"Four (High Ability)"}]'::jsonb,
            true)
    RETURNING id)
INSERT INTO survey_questions (template_id, sequence_no, question_text, question_type, counted_rating_values)
SELECT t.id, n, 'Rate your ability to achieve course outcome CO' || n, 'RATING',
       CASE WHEN n = 6 THEN ARRAY[2,3,4]::smallint[] ELSE NULL END
  FROM t, generate_series(1, 6) AS n;

-- ------------------------------------------------------------------ bootstrap for a new institution
CREATE OR REPLACE FUNCTION seed_institution_defaults(p_institution uuid) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    v_tpl uuid;
    v_new uuid;
BEGIN
    -- calculation policy v1 (DRAFT, workbook values). Must be approved by an authorised user before use.
    INSERT INTO calculation_policy_versions (institution_id, version_no, version_name, effective_from, notes)
    SELECT p_institution, 1, 'Initial policy (workbook defaults)', current_date,
           'Workbook values: formative/summative 50/50, direct/indirect 90/10, target 60, thresholds 50/60/70, ROUNDUP 2 decimals.'
     WHERE NOT EXISTS (SELECT 1 FROM calculation_policy_versions WHERE institution_id = p_institution);

    -- institution copy of the default assessment templates
    INSERT INTO assessment_config (institution_id, config_name, assessment_type, assessment_category, version_no, max_marks, weightage, structure, effective_from)
    SELECT p_institution, c.config_name, c.assessment_type, c.assessment_category, 1, c.max_marks, c.weightage, c.structure, current_date
      FROM assessment_config c
     WHERE c.institution_id IS NULL AND c.deleted_at IS NULL
       AND NOT EXISTS (SELECT 1 FROM assessment_config x WHERE x.institution_id = p_institution AND x.config_name = c.config_name);

    -- institution copy of the default survey
    FOR v_tpl IN SELECT id FROM survey_templates WHERE is_default AND institution_id IS NULL AND deleted_at IS NULL LOOP
        IF NOT EXISTS (SELECT 1 FROM survey_templates WHERE institution_id = p_institution AND parent_template_id = v_tpl) THEN
            INSERT INTO survey_templates (institution_id, parent_template_id, name, description, status, anonymity_mode, rating_scale, is_default)
            SELECT p_institution, id, name, description, 'DRAFT', anonymity_mode, rating_scale, true
              FROM survey_templates WHERE id = v_tpl
            RETURNING id INTO v_new;
            INSERT INTO survey_questions (template_id, sequence_no, question_text, question_type, options, is_required, counted_rating_values, include_in_attainment)
            SELECT v_new, sequence_no, question_text, question_type, options, is_required, counted_rating_values, include_in_attainment
              FROM survey_questions WHERE template_id = v_tpl AND deleted_at IS NULL;
        END IF;
    END LOOP;

    -- the twelve POs named in the blueprint (statements are filled in by the institution)
    INSERT INTO program_outcomes (institution_id, po_code, title)
    SELECT p_institution, 'PO' || n, t
      FROM unnest(ARRAY['Apply Knowledge','Solve Problems','Design/Development of Solution','Conduct Investigations','Use Modern Tools',
                        'Engineer and Society','Environment and Sustainability','Professional Ethics','Individual and Team Work',
                        'Communicate Effectively','Project Management and Finance','Life-long Learning'])
           WITH ORDINALITY AS x(t, n)
     WHERE NOT EXISTS (SELECT 1 FROM program_outcomes WHERE institution_id = p_institution AND po_code = 'PO' || x.n);
END $$;

-- Builds an assessment (groups + questions) from a configuration version. CIE-I/II/III are produced
-- by this function from data, not by code that knows about CIE-I/II/III.
CREATE OR REPLACE FUNCTION build_assessment_from_config(
    p_config uuid, p_course uuid, p_year uuid, p_semester uuid, p_name text, p_date date DEFAULT NULL, p_section uuid DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql AS $$
DECLARE
    c        assessment_config%ROWTYPE;
    v_id     uuid;
    v_group  uuid;
    g        jsonb;
    o        jsonb;
    q        jsonb;
    v_seq    smallint := 0;
BEGIN
    SELECT * INTO c FROM assessment_config WHERE id = p_config;
    IF NOT FOUND THEN RAISE EXCEPTION 'assessment_config % not found', p_config; END IF;

    INSERT INTO assessments (course_id, academic_year_id, semester_id, section_id, config_id, assessment_type, assessment_category,
                             assessment_name, assessment_date, max_marks, weightage)
    VALUES (p_course, p_year, p_semester, p_section, c.id, c.assessment_type, c.assessment_category,
            p_name, p_date, c.max_marks, c.weightage)
    RETURNING id INTO v_id;

    FOR g IN SELECT * FROM jsonb_array_elements(COALESCE(c.structure->'groups', '[]'::jsonb)) LOOP
        INSERT INTO question_choice_groups (assessment_id, group_no, group_name, selection_rule, pick_count, rule_definition)
        VALUES (v_id, (g->>'group_no')::smallint, g->>'name', COALESCE(g->>'rule', 'ALL'),
                NULLIF(g->>'pick', '')::smallint, COALESCE(g->'rule_definition', '{}'::jsonb))
        RETURNING id INTO v_group;
        FOR o IN SELECT * FROM jsonb_array_elements(g->'options') LOOP
            FOR q IN SELECT * FROM jsonb_array_elements(o->'questions') LOOP
                v_seq := v_seq + 1;
                INSERT INTO assessment_questions (assessment_id, choice_group_id, option_key, sequence_no, question_label,
                                                  main_question_no, sub_label, max_marks)
                VALUES (v_id, v_group, o->>'key', v_seq, q->>'label',
                        NULLIF(regexp_replace(q->>'label', '\D', '', 'g'), '')::smallint,
                        NULLIF(regexp_replace(q->>'label', '\d', '', 'g'), ''),
                        (q->>'max')::numeric);
            END LOOP;
        END LOOP;
    END LOOP;

    FOR q IN SELECT * FROM jsonb_array_elements(COALESCE(c.structure->'ungrouped', '[]'::jsonb)) LOOP
        v_seq := v_seq + 1;
        INSERT INTO assessment_questions (assessment_id, sequence_no, question_label, max_marks)
        VALUES (v_id, v_seq, q->>'label', (q->>'max')::numeric);
    END LOOP;
    RETURN v_id;
END $$;
