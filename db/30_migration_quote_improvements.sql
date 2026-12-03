-- Migracion 30: Mejoras en el sistema de cotizaciones (directas y abiertas)
-- 1. Revision/recotizacion sin perder el folio y versionado de cotizacion en bookings
-- 2. Fotografia de referencia en solicitudes abiertas (quote_requests)
-- 3. Indicador de inclusion de materiales en cotizaciones abiertas (quotes)

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS quote_revision_note VARCHAR(500),
    ADD COLUMN IF NOT EXISTS quote_version INTEGER NOT NULL DEFAULT 1;

ALTER TABLE quote_requests
    ADD COLUMN IF NOT EXISTS reference_image_url VARCHAR(500);

ALTER TABLE quotes
    ADD COLUMN IF NOT EXISTS includes_materials BOOLEAN NOT NULL DEFAULT TRUE;
