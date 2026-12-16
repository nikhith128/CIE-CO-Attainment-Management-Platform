-- V16: in-app notifications (safe workflow metadata; no academic calculation logic).

CREATE TABLE notifications (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id uuid NOT NULL REFERENCES institutions (id),
    user_id        uuid NOT NULL REFERENCES users (id),
    type           text NOT NULL,
    title          text NOT NULL,
    body           text,
    entity_type    text,
    entity_id      uuid,
    dedupe_key     text,
    read_at        timestamptz,
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    updated_by     uuid,
    deleted_at     timestamptz,
    CONSTRAINT ck_notifications_type CHECK (type <> '')
);

CREATE INDEX ix_notifications_user ON notifications (user_id, read_at, created_at DESC) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_notifications_dedupe ON notifications (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL AND deleted_at IS NULL;
SELECT register_table('notifications');
