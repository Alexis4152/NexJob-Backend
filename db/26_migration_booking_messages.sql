-- ============================================================
-- 26_migration_booking_messages.sql
-- Mensajeria / Chat interno por contratacion con filtro anti-fuga (Anti-Bypass).
-- ============================================================

CREATE TABLE IF NOT EXISTS booking_messages (
    id              BIGSERIAL PRIMARY KEY,
    booking_id      BIGINT NOT NULL REFERENCES bookings(id),
    sender_user_id  BIGINT NOT NULL REFERENCES users(id),
    sender_role     VARCHAR(20) NOT NULL CHECK (sender_role IN ('CLIENT', 'PROVIDER', 'ADMIN')),
    content         VARCHAR(1000) NOT NULL,
    was_filtered    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_booking_messages_booking_created
    ON booking_messages (booking_id, created_at ASC);
