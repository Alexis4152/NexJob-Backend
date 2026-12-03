-- ============================================================
-- 25_migration_kyc_and_digital_badge.sql
-- Expediente de verificacion documental (KYC Mexico: CURP, INE frente/reverso,
-- comprobante de domicilio) y estado de revision del prestador.
-- ============================================================

ALTER TABLE provider_profiles
    ADD COLUMN IF NOT EXISTS curp VARCHAR(18),
    ADD COLUMN IF NOT EXISTS ine_front_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS ine_back_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS address_proof_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS kyc_status VARCHAR(20) NOT NULL DEFAULT 'NO_ENVIADO',
    ADD COLUMN IF NOT EXISTS kyc_rejection_reason VARCHAR(500),
    ADD COLUMN IF NOT EXISTS kyc_submitted_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS kyc_reviewed_at TIMESTAMP;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_provider_profiles_kyc_status'
    ) THEN
        ALTER TABLE provider_profiles
            ADD CONSTRAINT chk_provider_profiles_kyc_status
            CHECK (kyc_status IN ('NO_ENVIADO', 'EN_REVISION', 'APROBADO', 'RECHAZADO'));
    END IF;
END $$;

UPDATE provider_profiles
SET kyc_status = 'APROBADO'
WHERE is_verified = TRUE AND kyc_status = 'NO_ENVIADO';
