-- ============================================================
-- V4: Consultas previas de clientes a prestadores (ProviderDetail)
-- ============================================================

CREATE TABLE IF NOT EXISTS provider_inquiries (
    id                  BIGSERIAL PRIMARY KEY,
    provider_profile_id BIGINT        NOT NULL REFERENCES provider_profiles(id) ON DELETE CASCADE,
    client_id           BIGINT        NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    service_offering_id BIGINT        REFERENCES service_offerings(id) ON DELETE SET NULL,
    question            VARCHAR(1000) NOT NULL,
    was_filtered        BOOLEAN       NOT NULL DEFAULT FALSE,
    reply               VARCHAR(1000),
    replied_at          TIMESTAMP,
    created_at          TIMESTAMP     NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_provider_inquiries_provider_id ON provider_inquiries(provider_profile_id);
CREATE INDEX IF NOT EXISTS idx_provider_inquiries_client_id ON provider_inquiries(client_id);
