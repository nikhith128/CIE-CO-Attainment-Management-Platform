-- V1: shared conventions, extensions and helper functions (Member 1)
-- Target: PostgreSQL 15+ (uses UNIQUE ... NULLS NOT DISTINCT, built-in gen_random_uuid()).
-- Conventions: see docs/CONVENTIONS.md

CREATE EXTENSION IF NOT EXISTS btree_gist;   -- for non-overlapping effective-date ranges

-- Keeps updated_at / updated_by current on every table.
-- The backend sets  SET LOCAL app.user_id = '<uuid>'  at the start of each transaction.
CREATE OR REPLACE FUNCTION set_audit_columns() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_user uuid := NULLIF(current_setting('app.user_id', true), '')::uuid;
BEGIN
    IF TG_OP = 'INSERT' THEN
        NEW.created_at := COALESCE(NEW.created_at, now());
        NEW.updated_at := NEW.created_at;
        NEW.updated_by := COALESCE(NEW.updated_by, v_user);
    ELSE
        NEW.created_at := OLD.created_at;
        NEW.updated_at := now();
        NEW.updated_by := COALESCE(v_user, NEW.updated_by);
    END IF;
    RETURN NEW;
END $$;

-- Append-only / history tables: rows may never be deleted, and only the columns
-- listed in the trigger arguments may change (for example superseded_at).
CREATE OR REPLACE FUNCTION enforce_append_only() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    v_mutable text[] := ARRAY['updated_at', 'updated_by'] || TG_ARGV;
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION '% is append-only: rows cannot be deleted (history must be kept)', TG_TABLE_NAME
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    IF (to_jsonb(NEW) - v_mutable) IS DISTINCT FROM (to_jsonb(OLD) - v_mutable) THEN
        RAISE EXCEPTION '% is append-only: create a new version instead of editing a row', TG_TABLE_NAME
            USING ERRCODE = 'integrity_constraint_violation';
    END IF;
    RETURN NEW;
END $$;

-- Registers a table with the shared conventions:
--   * FK updated_by -> users(id)
--   * set_audit_columns trigger
-- Every table calls this once, right after CREATE TABLE.
-- (users must already exist; institutions/departments are registered in V2 after users.)
CREATE OR REPLACE FUNCTION register_table(p_table regclass) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    v_name text := p_table::text;
BEGIN
    EXECUTE format(
        'ALTER TABLE %s ADD CONSTRAINT %I FOREIGN KEY (updated_by) REFERENCES users(id)',
        v_name, 'fk_' || replace(v_name, '"', '') || '_updated_by');
    EXECUTE format(
        'CREATE TRIGGER trg_%s_audit_cols BEFORE INSERT OR UPDATE ON %s
         FOR EACH ROW EXECUTE FUNCTION set_audit_columns()',
        replace(v_name, '"', ''), v_name);
END $$;

-- Makes a table append-only (history tables). Extra arguments = columns that may still change.
CREATE OR REPLACE FUNCTION make_append_only(p_table regclass, VARIADIC p_mutable text[] DEFAULT ARRAY[]::text[])
RETURNS void LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format(
        'CREATE TRIGGER trg_%s_append_only BEFORE UPDATE OR DELETE ON %s
         FOR EACH ROW EXECUTE FUNCTION enforce_append_only(%s)',
        replace(p_table::text, '"', ''), p_table::text,
        COALESCE((SELECT string_agg(quote_literal(c), ',') FROM unnest(p_mutable) c), ''));
END $$;
