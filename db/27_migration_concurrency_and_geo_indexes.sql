-- ============================================================
-- Migracion 27: Blindaje de concurrencia (@Version + indice unico
-- parcial de horarios activos) e indice geoespacial (lat/lng).
-- ============================================================

ALTER TABLE provider_profiles
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_provider_profiles_lat_lng
    ON provider_profiles (latitude, longitude)
    WHERE latitude IS NOT NULL AND longitude IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_bookings_provider_active_slot
    ON bookings (provider_profile_id, scheduled_at)
    WHERE scheduled_at IS NOT NULL
      AND status NOT IN ('RECHAZADO', 'CANCELADO');
