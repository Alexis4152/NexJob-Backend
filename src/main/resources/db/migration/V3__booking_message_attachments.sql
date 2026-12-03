-- ============================================================
-- V3: Adjuntos fotograficos en el chat interno (booking_messages)
-- ============================================================

ALTER TABLE booking_messages
    ADD COLUMN IF NOT EXISTS attachment_url VARCHAR(500);
