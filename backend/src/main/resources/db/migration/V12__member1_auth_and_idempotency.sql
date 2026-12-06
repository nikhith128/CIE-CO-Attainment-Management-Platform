-- V12: Member 1 support tables.
--
-- PROVISIONAL: these tables are owned by Member 1 (Foundation and Security) and are not part of the
-- database team's reviewed schema yet. Existing V1-V11 tables are NOT modified. Revisit when the
-- database team freezes the schema; this migration may be renumbered, extended or folded in.
--
-- Only additive tables are created:
--   * idempotency_keys        - durable Idempotency-Key replay protection (docs/10 section 5.1)
--   * auth_token_revocations  - JWT jti revocation so logout invalidates a token before expiry
--   * login_attempts          - failed-login counting, lockout and login rate limiting

-- ---------------------------------------------------------------- idempotency_keys
CREATE TABLE idempotency_keys (
    id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id   uuid REFERENCES institutions (id),
    actor_id         uuid NOT NULL REFERENCES users (id),
    http_method      text NOT NULL,
    request_path     text NOT NULL,
    idempotency_key  text NOT NULL,
    request_hash     text NOT NULL,
    status           text NOT NULL DEFAULT 'IN_PROGRESS',
    response_status  integer,
    response_body    jsonb,
    expires_at       timestamptz NOT NULL,
    created_at       timestamptz NOT NULL DEFAULT now(),
    updated_at       timestamptz NOT NULL DEFAULT now(),
    updated_by       uuid,
    CONSTRAINT ck_idempotency_keys_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_idempotency_keys_key_length CHECK (char_length(idempotency_key) BETWEEN 1 AND 200),
    CONSTRAINT ck_idempotency_keys_method CHECK (http_method IN ('POST', 'PUT', 'PATCH', 'DELETE')),
    CONSTRAINT ck_idempotency_keys_completed CHECK (
        status <> 'COMPLETED' OR response_status IS NOT NULL)
);
COMMENT ON TABLE idempotency_keys IS
    'PROVISIONAL (V12): one row per actor + method + path + Idempotency-Key; rows expire after the configured TTL.';

-- Scoping rule from ADR-001: same key + same actor + same endpoint means the same logical request.
CREATE UNIQUE INDEX uq_idempotency_keys_scope
    ON idempotency_keys (actor_id, http_method, request_path, idempotency_key);
CREATE INDEX ix_idempotency_keys_expires ON idempotency_keys (expires_at);
CREATE INDEX ix_idempotency_keys_institution ON idempotency_keys (institution_id);
SELECT register_table('idempotency_keys');

-- ------------------------------------------------------- auth_token_revocations
CREATE TABLE auth_token_revocations (
    id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    jti          uuid NOT NULL,
    user_id      uuid NOT NULL REFERENCES users (id),
    revoked_at   timestamptz NOT NULL DEFAULT now(),
    expires_at   timestamptz NOT NULL,          -- token expiry; rows can be purged afterwards
    reason       text,
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    updated_by   uuid,
    CONSTRAINT ck_auth_token_revocations_expiry CHECK (expires_at > revoked_at)
);
COMMENT ON TABLE auth_token_revocations IS
    'PROVISIONAL (V12): revokes an individual access token by its jti on logout. Purge rows past expires_at.';

CREATE UNIQUE INDEX uq_auth_token_revocations_jti ON auth_token_revocations (jti);
CREATE INDEX ix_auth_token_revocations_user ON auth_token_revocations (user_id);
CREATE INDEX ix_auth_token_revocations_expires ON auth_token_revocations (expires_at);
SELECT register_table('auth_token_revocations');

-- --------------------------------------------------------------- login_attempts
CREATE TABLE login_attempts (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid REFERENCES institutions (id),
    user_id         uuid REFERENCES users (id),      -- NULL when the email is unknown
    email           text NOT NULL,                   -- attempted identifier, lower-cased
    successful      boolean NOT NULL,
    failure_reason  text,
    ip_address      inet,
    user_agent      text,
    attempted_at    timestamptz NOT NULL DEFAULT now(),
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    updated_by      uuid,
    CONSTRAINT ck_login_attempts_email CHECK (email = lower(btrim(email)) AND email <> ''),
    CONSTRAINT ck_login_attempts_failure CHECK (successful OR failure_reason IS NOT NULL)
);
COMMENT ON TABLE login_attempts IS
    'PROVISIONAL (V12): failed-login and lockout history. Retention and purge policy are [PENDING].';

CREATE INDEX ix_login_attempts_user_time ON login_attempts (user_id, attempted_at DESC);
CREATE INDEX ix_login_attempts_email_time ON login_attempts (email, attempted_at DESC);
CREATE INDEX ix_login_attempts_ip_time ON login_attempts (ip_address, attempted_at DESC);
SELECT register_table('login_attempts');
