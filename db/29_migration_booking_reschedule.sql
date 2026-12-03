-- ============================================================
-- 29. REPROGRAMACION DE CITA CON APROBACION DEL CLIENTE
-- ============================================================

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS proposed_scheduled_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS proposed_scheduled_end_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS reschedule_reason VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS reschedule_status VARCHAR(20) NOT NULL DEFAULT 'NINGUNO',
    ADD COLUMN IF NOT EXISTS reschedule_requested_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS reschedule_response_note VARCHAR(500);
