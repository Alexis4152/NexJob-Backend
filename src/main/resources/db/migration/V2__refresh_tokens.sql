-- ============================================================
-- V2: Refresh Tokens rotativos y revocables por sesion/usuario
-- ============================================================

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id                BIGSERIAL PRIMARY KEY,
    user_id           BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    family_id         VARCHAR(64)  NOT NULL,
    token_hash        VARCHAR(128) NOT NULL UNIQUE,
    expires_at        TIMESTAMP    NOT NULL,
    revoked_at        TIMESTAMP,
    replaced_by_hash  VARCHAR(128),
    user_agent        VARCHAR(255),
    ip_address        VARCHAR(64),
    created_at        TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user_id ON refresh_tokens(user_id);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_family_id ON refresh_tokens(family_id);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_expires_at ON refresh_tokens(expires_at);
