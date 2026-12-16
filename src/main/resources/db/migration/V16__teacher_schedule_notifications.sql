ALTER TABLE notifications
    ADD COLUMN IF NOT EXISTS category VARCHAR(32) NOT NULL DEFAULT 'GENERAL',
    ADD COLUMN IF NOT EXISTS title VARCHAR(160),
    ADD COLUMN IF NOT EXISTS action_url VARCHAR(255),
    ADD COLUMN IF NOT EXISTS event_key VARCHAR(120);

CREATE INDEX IF NOT EXISTS idx_notifications_user_created
    ON notifications (user_id, is_read, created_at DESC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_notifications_user_event_key
    ON notifications (user_id, event_key)
    WHERE event_key IS NOT NULL;