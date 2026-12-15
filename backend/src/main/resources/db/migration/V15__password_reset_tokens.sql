-- V15: password reset tokens for self-service and admin-triggered password resets.

CREATE TABLE password_reset_tokens (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institutions (id),
    user_id         uuid NOT NULL REFERENCES users (id),
    token_hash      text NOT NULL,
    expires_at      timestamptz NOT NULL,
    used_at         timestamptz,
    requested_ip    inet,
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    updated_by      uuid,
    CONSTRAINT ck_password_reset_tokens_hash CHECK (token_hash <> ''),
    CONSTRAINT ck_password_reset_tokens_expiry CHECK (expires_at > created_at)
);

CREATE UNIQUE INDEX uq_password_reset_tokens_hash ON password_reset_tokens (token_hash);
CREATE INDEX ix_password_reset_tokens_user ON password_reset_tokens (user_id, expires_at DESC);
CREATE INDEX ix_password_reset_tokens_expires ON password_reset_tokens (expires_at);
SELECT register_table('password_reset_tokens');
