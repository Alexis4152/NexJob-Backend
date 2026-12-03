-- ============================================================
-- V1: Baseline completo del esquema NexJob (PostgreSQL 14+)
-- Consolida el esquema base, datos semilla y migraciones 01..31.
-- ============================================================

-- ============ 1. ROLES Y USUARIOS ============

CREATE TABLE IF NOT EXISTS roles (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(30) NOT NULL UNIQUE CHECK (name IN ('ADMIN', 'CLIENT', 'PROVIDER')),
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS users (
    id                  BIGSERIAL PRIMARY KEY,
    email               VARCHAR(150) NOT NULL UNIQUE,
    password_hash       VARCHAR(255) NOT NULL,
    first_name          VARCHAR(100) NOT NULL,
    last_name           VARCHAR(100) NOT NULL,
    phone               VARCHAR(30),
    city                VARCHAR(100),
    postal_code         VARCHAR(5),
    age                 INTEGER,
    profile_image_url   VARCHAR(255),
    email_verified      BOOLEAN NOT NULL DEFAULT FALSE,
    role_id             BIGINT NOT NULL REFERENCES roles(id),
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id  BIGINT REFERENCES users(id),
    updated_at          TIMESTAMP,
    updated_by_user_id  BIGINT REFERENCES users(id),
    deleted_at          TIMESTAMP,
    deleted_by_user_id  BIGINT REFERENCES users(id)
);

CREATE INDEX IF NOT EXISTS idx_users_email ON users(email);
CREATE INDEX IF NOT EXISTS idx_users_role_id ON users(role_id);

-- ============ 2. RECUPERACION DE CONTRASENA Y VERIFICACION DE CORREO ============

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT NOT NULL REFERENCES users(id),
    token               VARCHAR(100) NOT NULL UNIQUE,
    attempts            INTEGER NOT NULL DEFAULT 0,
    expires_at          TIMESTAMP NOT NULL,
    used_at             TIMESTAMP,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_password_reset_tokens_token ON password_reset_tokens(token);
CREATE INDEX IF NOT EXISTS idx_password_reset_tokens_user_id ON password_reset_tokens(user_id);

CREATE TABLE IF NOT EXISTS email_verification_codes (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT NOT NULL REFERENCES users(id),
    code                VARCHAR(100) NOT NULL UNIQUE,
    attempts            INTEGER NOT NULL DEFAULT 0,
    expires_at          TIMESTAMP NOT NULL,
    used_at             TIMESTAMP,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_email_verification_codes_user_id ON email_verification_codes(user_id);

-- ============ 3. CATEGORIAS DE SERVICIO ============

CREATE TABLE IF NOT EXISTS categories (
    id                  BIGSERIAL PRIMARY KEY,
    name                VARCHAR(100) NOT NULL,
    slug                VARCHAR(120) NOT NULL UNIQUE,
    description         VARCHAR(500),
    icon                VARCHAR(10),
    intake_fields_json  TEXT,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id  BIGINT REFERENCES users(id),
    updated_at          TIMESTAMP,
    updated_by_user_id  BIGINT REFERENCES users(id),
    deleted_at          TIMESTAMP,
    deleted_by_user_id  BIGINT REFERENCES users(id)
);

CREATE INDEX IF NOT EXISTS idx_categories_slug ON categories(slug);

-- ============ 4. PERFILES DE PRESTADOR DE SERVICIO + KYC ============

CREATE TABLE IF NOT EXISTS provider_profiles (
    id                      BIGSERIAL PRIMARY KEY,
    user_id                 BIGINT NOT NULL UNIQUE REFERENCES users(id),
    business_name           VARCHAR(150) NOT NULL,
    bio                     VARCHAR(1000),
    years_experience        INTEGER,
    city                    VARCHAR(100),
    postal_code             VARCHAR(10),
    latitude                NUMERIC(9,6),
    longitude               NUMERIC(9,6),
    profile_image_url       VARCHAR(500),
    service_days            VARCHAR(20) CHECK (service_days IN ('LUN_VIE','LUN_SAB','LUN_DOM','SAB_DOM')),
    service_hours           VARCHAR(20) CHECK (service_hours IN ('H08_17','H09_18','H08_20','H24')),
    average_rating          NUMERIC(3,2) NOT NULL DEFAULT 0,
    total_reviews           INTEGER NOT NULL DEFAULT 0,
    is_verified             BOOLEAN NOT NULL DEFAULT FALSE,
    email_verified          BOOLEAN NOT NULL DEFAULT FALSE,
    phone_verified          BOOLEAN NOT NULL DEFAULT FALSE,
    profile_complete        BOOLEAN NOT NULL DEFAULT FALSE,
    curp                    VARCHAR(18),
    ine_front_url           VARCHAR(500),
    ine_back_url            VARCHAR(500),
    address_proof_url       VARCHAR(500),
    kyc_status              VARCHAR(20) NOT NULL DEFAULT 'NO_ENVIADO',
    kyc_rejection_reason    VARCHAR(500),
    kyc_submitted_at        TIMESTAMP,
    kyc_reviewed_at         TIMESTAMP,
    clabe                   VARCHAR(18),
    bank_name               VARCHAR(80),
    version                 BIGINT NOT NULL DEFAULT 0,
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id      BIGINT REFERENCES users(id),
    updated_at              TIMESTAMP,
    updated_by_user_id      BIGINT REFERENCES users(id),
    deleted_at              TIMESTAMP,
    deleted_by_user_id      BIGINT REFERENCES users(id)
);

CREATE INDEX IF NOT EXISTS idx_provider_profiles_user_id ON provider_profiles(user_id);
CREATE INDEX IF NOT EXISTS idx_provider_profiles_city ON provider_profiles(city);
CREATE INDEX IF NOT EXISTS idx_provider_profiles_lat_lng
    ON provider_profiles(latitude, longitude)
    WHERE latitude IS NOT NULL AND longitude IS NOT NULL;

CREATE TABLE IF NOT EXISTS provider_categories (
    provider_profile_id BIGINT NOT NULL REFERENCES provider_profiles(id),
    category_id         BIGINT NOT NULL REFERENCES categories(id),
    PRIMARY KEY (provider_profile_id, category_id)
);
CREATE INDEX IF NOT EXISTS idx_provider_categories_category_id ON provider_categories(category_id);

CREATE TABLE IF NOT EXISTS provider_time_off (
    id                  BIGSERIAL PRIMARY KEY,
    provider_profile_id BIGINT NOT NULL REFERENCES provider_profiles(id),
    start_at            TIMESTAMP NOT NULL,
    end_at              TIMESTAMP NOT NULL,
    reason              VARCHAR(255),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_provider_time_off_provider_range ON provider_time_off(provider_profile_id, start_at, end_at);

-- ============ 5. SERVICIOS OFRECIDOS ============

CREATE TABLE IF NOT EXISTS service_offerings (
    id                          BIGSERIAL PRIMARY KEY,
    provider_profile_id         BIGINT NOT NULL REFERENCES provider_profiles(id),
    category_id                 BIGINT NOT NULL REFERENCES categories(id),
    title                       VARCHAR(200) NOT NULL,
    description                 VARCHAR(2000),
    includes_description        VARCHAR(1000),
    excludes_description        VARCHAR(1000),
    price                       NUMERIC(12,2) NOT NULL CHECK (price >= 0),
    price_type                  VARCHAR(20) NOT NULL CHECK (price_type IN ('FIJO', 'POR_HORA', 'COTIZACION')),
    estimated_duration_value    INTEGER,
    estimated_duration_unit     VARCHAR(20) NOT NULL DEFAULT 'MINUTOS' CHECK (estimated_duration_unit IN ('MINUTOS', 'DIAS', 'SEMANAS', 'MESES')),
    at_client_location          BOOLEAN NOT NULL DEFAULT TRUE,
    is_active                   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at                  TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id          BIGINT REFERENCES users(id),
    updated_at                  TIMESTAMP,
    updated_by_user_id          BIGINT REFERENCES users(id),
    deleted_at                  TIMESTAMP,
    deleted_by_user_id          BIGINT REFERENCES users(id)
);

CREATE INDEX IF NOT EXISTS idx_service_offerings_provider_id ON service_offerings(provider_profile_id);
CREATE INDEX IF NOT EXISTS idx_service_offerings_category_id ON service_offerings(category_id);

CREATE TABLE IF NOT EXISTS service_images (
    id                  BIGSERIAL PRIMARY KEY,
    service_offering_id BIGINT NOT NULL REFERENCES service_offerings(id),
    url                 VARCHAR(500) NOT NULL,
    sort_order          INTEGER NOT NULL DEFAULT 0,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_service_images_service_id ON service_images(service_offering_id);

-- ============ 6. CONTRATACIONES, MENSAJES, PAGOS Y RESENAS ============

CREATE TABLE IF NOT EXISTS bookings (
    id                          BIGSERIAL PRIMARY KEY,
    folio                       VARCHAR(30) NOT NULL UNIQUE,
    client_id                   BIGINT NOT NULL REFERENCES users(id),
    provider_profile_id         BIGINT NOT NULL REFERENCES provider_profiles(id),
    service_offering_id         BIGINT NOT NULL REFERENCES service_offerings(id),
    agreed_price                NUMERIC(12,2) NOT NULL CHECK (agreed_price >= 0),
    description                 VARCHAR(1000),
    address_line                VARCHAR(255),
    city                        VARCHAR(100),
    requires_onsite_visit       BOOLEAN NOT NULL DEFAULT FALSE,
    onsite_visit_proposed_by    VARCHAR(20),
    diagnostic_visit_fee        NUMERIC(12,2),
    diagnostic_fee_deductible   BOOLEAN NOT NULL DEFAULT TRUE,
    estimated_min_price         NUMERIC(12,2),
    estimated_max_price         NUMERIC(12,2),
    onsite_visit_notes          VARCHAR(1000),
    onsite_visit_status         VARCHAR(30) NOT NULL DEFAULT 'NINGUNA',
    onsite_visit_proposed_at    TIMESTAMP,
    onsite_visit_response_note  VARCHAR(500),
    intake_answers_json         TEXT,
    reference_image_url         VARCHAR(500),
    quote_items_json            TEXT,
    quote_note                  VARCHAR(1000),
    quote_total                 NUMERIC(12,2),
    quote_sent_at               TIMESTAMP,
    quote_revision_note         VARCHAR(500),
    quote_version               INTEGER NOT NULL DEFAULT 1,
    estimated_delivery_date     DATE,
    scheduled_at                TIMESTAMP,
    scheduled_end_at            TIMESTAMP,
    proposed_scheduled_at       TIMESTAMP,
    proposed_scheduled_end_at   TIMESTAMP,
    reschedule_reason           VARCHAR(1000),
    reschedule_status           VARCHAR(20) NOT NULL DEFAULT 'NINGUNO',
    reschedule_requested_at     TIMESTAMP,
    reschedule_response_note    VARCHAR(500),
    extra_charge_amount         NUMERIC(12,2),
    extra_charge_reason         VARCHAR(1000),
    extra_charge_status         VARCHAR(20) NOT NULL DEFAULT 'NINGUNO',
    status                      VARCHAR(20) NOT NULL DEFAULT 'SOLICITADO'
                                CHECK (status IN ('SOLICITADO','COTIZADO','COTIZACION_ACEPTADA','ACEPTADO','EN_PROCESO','CONCLUIDO','EN_DISPUTA','APROBADO','RECHAZADO','CANCELADO')),
    payment_method              VARCHAR(20) NOT NULL CHECK (payment_method IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
    urgency                     VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADO' CHECK (urgency IN ('URGENTE','PRONTO','PROGRAMADO')),
    cancelled_reason            VARCHAR(500),
    dispute_reason              VARCHAR(1000),
    dispute_evidence_url        VARCHAR(500),
    dispute_resolution_note     VARCHAR(1000),
    disputed_at                 TIMESTAMP,
    dispute_resolved_at         TIMESTAMP,
    version                     BIGINT NOT NULL DEFAULT 0,
    is_active                   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at                  TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id          BIGINT REFERENCES users(id),
    updated_at                  TIMESTAMP,
    updated_by_user_id          BIGINT REFERENCES users(id),
    deleted_at                  TIMESTAMP,
    deleted_by_user_id          BIGINT REFERENCES users(id)
);

CREATE INDEX IF NOT EXISTS idx_bookings_folio ON bookings(folio);
CREATE INDEX IF NOT EXISTS idx_bookings_client_id ON bookings(client_id);
CREATE INDEX IF NOT EXISTS idx_bookings_provider_id ON bookings(provider_profile_id);
CREATE INDEX IF NOT EXISTS idx_bookings_status ON bookings(status);
CREATE INDEX IF NOT EXISTS idx_bookings_created_at ON bookings(created_at);
CREATE UNIQUE INDEX IF NOT EXISTS uq_bookings_provider_active_slot
    ON bookings (provider_profile_id, scheduled_at)
    WHERE scheduled_at IS NOT NULL
      AND status NOT IN ('RECHAZADO', 'CANCELADO');

CREATE TABLE IF NOT EXISTS booking_status_history (
    id                  BIGSERIAL PRIMARY KEY,
    booking_id          BIGINT NOT NULL REFERENCES bookings(id),
    previous_status     VARCHAR(20),
    new_status          VARCHAR(20) NOT NULL,
    changed_by_user_id  BIGINT REFERENCES users(id),
    changed_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    note                VARCHAR(500)
);
CREATE INDEX IF NOT EXISTS idx_booking_status_history_booking_id ON booking_status_history(booking_id);

CREATE TABLE IF NOT EXISTS booking_evidences (
    id                  BIGSERIAL PRIMARY KEY,
    booking_id          BIGINT NOT NULL REFERENCES bookings(id),
    url                 VARCHAR(500) NOT NULL,
    description         VARCHAR(500),
    stage               VARCHAR(20) DEFAULT 'DESPUES',
    created_by_user_id  BIGINT REFERENCES users(id),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_booking_evidences_booking_id ON booking_evidences(booking_id);

CREATE TABLE IF NOT EXISTS booking_messages (
    id              BIGSERIAL PRIMARY KEY,
    booking_id      BIGINT NOT NULL REFERENCES bookings(id),
    sender_user_id  BIGINT NOT NULL REFERENCES users(id),
    sender_role     VARCHAR(20) NOT NULL CHECK (sender_role IN ('CLIENT', 'PROVIDER', 'ADMIN')),
    content         VARCHAR(1000) NOT NULL,
    was_filtered    BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_booking_messages_booking_created ON booking_messages(booking_id, created_at ASC);

CREATE TABLE IF NOT EXISTS payments (
    id                  BIGSERIAL PRIMARY KEY,
    booking_id          BIGINT NOT NULL UNIQUE REFERENCES bookings(id),
    method              VARCHAR(20) NOT NULL CHECK (method IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA')),
    amount              NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    commission_amount   NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    provider_net_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    payout_reference    VARCHAR(80),
    status              VARCHAR(20) NOT NULL CHECK (status IN ('PENDIENTE','LIBERADO','RECHAZADO')),
    card_last4          VARCHAR(4),
    proof_url           VARCHAR(500),
    transaction_id      VARCHAR(60),
    released_at         TIMESTAMP,
    released_by_user_id BIGINT REFERENCES users(id),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_payments_booking_id ON payments(booking_id);

CREATE TABLE IF NOT EXISTS reviews (
    id                      BIGSERIAL PRIMARY KEY,
    booking_id              BIGINT NOT NULL UNIQUE REFERENCES bookings(id),
    client_id               BIGINT NOT NULL REFERENCES users(id),
    provider_profile_id     BIGINT NOT NULL REFERENCES provider_profiles(id),
    rating                  INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment                 VARCHAR(1000),
    provider_reply          VARCHAR(1000),
    provider_replied_at     TIMESTAMP,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_reviews_provider_id ON reviews(provider_profile_id);

-- ============ 7. SOLICITUDES ABIERTAS DE COTIZACION ============

CREATE TABLE IF NOT EXISTS quote_requests (
    id                      BIGSERIAL PRIMARY KEY,
    client_id               BIGINT NOT NULL REFERENCES users(id),
    category_id             BIGINT NOT NULL REFERENCES categories(id),
    description             VARCHAR(1000),
    address_line            VARCHAR(255) NOT NULL,
    city                    VARCHAR(100) NOT NULL,
    postal_code             VARCHAR(5),
    latitude                NUMERIC(9,6),
    longitude               NUMERIC(9,6),
    scheduled_at            TIMESTAMP NOT NULL,
    requires_onsite_visit   BOOLEAN NOT NULL DEFAULT FALSE,
    intake_answers_json     TEXT,
    reference_image_url     VARCHAR(500),
    payment_method          VARCHAR(20) NOT NULL CHECK (payment_method IN ('EFECTIVO','TARJETA','TRANSFERENCIA')),
    urgency                 VARCHAR(20) NOT NULL CHECK (urgency IN ('URGENTE','PRONTO','PROGRAMADO')),
    status                  VARCHAR(20) NOT NULL DEFAULT 'ABIERTA' CHECK (status IN ('ABIERTA','CERRADA','EXPIRADA')),
    resulting_booking_id    BIGINT REFERENCES bookings(id),
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id      BIGINT REFERENCES users(id),
    updated_at              TIMESTAMP,
    updated_by_user_id      BIGINT REFERENCES users(id),
    deleted_at              TIMESTAMP,
    deleted_by_user_id      BIGINT REFERENCES users(id)
);

CREATE INDEX IF NOT EXISTS idx_quote_requests_client_id ON quote_requests(client_id);
CREATE INDEX IF NOT EXISTS idx_quote_requests_status ON quote_requests(status);
CREATE INDEX IF NOT EXISTS idx_quote_requests_created_at ON quote_requests(created_at);

CREATE TABLE IF NOT EXISTS quote_request_recipients (
    id                      BIGSERIAL PRIMARY KEY,
    quote_request_id        BIGINT NOT NULL REFERENCES quote_requests(id),
    provider_profile_id     BIGINT NOT NULL REFERENCES provider_profiles(id),
    declined                BOOLEAN NOT NULL DEFAULT FALSE,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (quote_request_id, provider_profile_id)
);
CREATE INDEX IF NOT EXISTS idx_qrr_quote_request_id ON quote_request_recipients(quote_request_id);
CREATE INDEX IF NOT EXISTS idx_qrr_provider_id ON quote_request_recipients(provider_profile_id);

CREATE TABLE IF NOT EXISTS quotes (
    id                      BIGSERIAL PRIMARY KEY,
    quote_request_id        BIGINT NOT NULL REFERENCES quote_requests(id),
    provider_profile_id     BIGINT NOT NULL REFERENCES provider_profiles(id),
    service_offering_id     BIGINT NOT NULL REFERENCES service_offerings(id),
    price                   NUMERIC(12,2) NOT NULL CHECK (price > 0),
    available_at            TIMESTAMP NOT NULL,
    note                    VARCHAR(500),
    includes_materials      BOOLEAN NOT NULL DEFAULT TRUE,
    status                  VARCHAR(20) NOT NULL DEFAULT 'ENVIADA' CHECK (status IN ('ENVIADA','ELEGIDA','DESCARTADA')),
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (quote_request_id, provider_profile_id)
);
CREATE INDEX IF NOT EXISTS idx_quotes_quote_request_id ON quotes(quote_request_id);

CREATE TABLE IF NOT EXISTS provider_quote_catalog_items (
    id                  BIGSERIAL PRIMARY KEY,
    provider_profile_id BIGINT NOT NULL REFERENCES provider_profiles(id),
    category_id         BIGINT REFERENCES categories(id),
    concept             VARCHAR(200) NOT NULL,
    default_quantity    NUMERIC(10,2) NOT NULL DEFAULT 1.00,
    unit                VARCHAR(40) NOT NULL DEFAULT 'pieza',
    unit_cost           NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    item_type           VARCHAR(30) NOT NULL DEFAULT 'MATERIAL',
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_provider_quote_catalog_provider_id ON provider_quote_catalog_items(provider_profile_id);

-- ============ 8. NOTIFICACIONES, SOPORTE, ANALITICA Y CONFIGURACION ============

CREATE TABLE IF NOT EXISTS notifications (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id),
    booking_id  BIGINT REFERENCES bookings(id),
    type        VARCHAR(40) NOT NULL,
    title       VARCHAR(150) NOT NULL,
    body        VARCHAR(500) NOT NULL,
    link        VARCHAR(300),
    is_read     BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_notifications_user_id ON notifications(user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_user_unread ON notifications(user_id) WHERE is_read = FALSE;

CREATE TABLE IF NOT EXISTS support_tickets (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT REFERENCES users(id),
    booking_id          BIGINT REFERENCES bookings(id),
    contact_email       VARCHAR(150) NOT NULL,
    subject             VARCHAR(200) NOT NULL,
    category            VARCHAR(30) NOT NULL CHECK (category IN ('PROBLEMA_TECNICO','QUEJA_SERVICIO','DISPUTA_CONTRATACION','SUGERENCIA','OTRO')),
    message             VARCHAR(2000) NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'ABIERTO' CHECK (status IN ('ABIERTO','EN_REVISION','RESUELTO','CERRADO')),
    admin_response      VARCHAR(2000),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    resolved_at         TIMESTAMP,
    resolved_by_user_id BIGINT REFERENCES users(id)
);
CREATE INDEX IF NOT EXISTS idx_support_tickets_status ON support_tickets(status);
CREATE INDEX IF NOT EXISTS idx_support_tickets_user_id ON support_tickets(user_id);

CREATE TABLE IF NOT EXISTS page_views (
    id                  BIGSERIAL PRIMARY KEY,
    visitor_id          VARCHAR(64) NOT NULL,
    path                VARCHAR(255) NOT NULL,
    referrer            VARCHAR(500),
    duration_seconds    INTEGER,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_page_views_created_at ON page_views(created_at);
CREATE INDEX IF NOT EXISTS idx_page_views_visitor_id ON page_views(visitor_id);

CREATE TABLE IF NOT EXISTS postal_codes (
    id                 BIGSERIAL PRIMARY KEY,
    country_code       VARCHAR(2)   NOT NULL,
    postal_code        VARCHAR(10)  NOT NULL,
    place_name         VARCHAR(180),
    admin_name1        VARCHAR(100),
    admin_code1        VARCHAR(20),
    admin_name2        VARCHAR(100),
    admin_code2        VARCHAR(20),
    admin_name3        VARCHAR(100),
    admin_code3        VARCHAR(20),
    latitude           NUMERIC(9,6),
    longitude          NUMERIC(9,6),
    accuracy           SMALLINT
);
CREATE INDEX IF NOT EXISTS idx_postal_codes_postal_code ON postal_codes(postal_code);

CREATE TABLE IF NOT EXISTS platform_config (
    id                  BIGSERIAL PRIMARY KEY,
    platform_name       VARCHAR(150) NOT NULL,
    legal_name          VARCHAR(150),
    contact_email       VARCHAR(150),
    contact_phone       VARCHAR(30),
    logo_url            VARCHAR(500),
    primary_color       VARCHAR(10) NOT NULL DEFAULT '#155DEA',
    secondary_color     VARCHAR(10) NOT NULL DEFAULT '#0F172A',
    commission_percent  NUMERIC(5,2) NOT NULL DEFAULT 12.00,
    onsite_visit_fee    NUMERIC(12,2) NOT NULL DEFAULT 200.00,
    welcome_message     VARCHAR(500),
    footer_text         VARCHAR(500),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_by_user_id  BIGINT REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS email_config (
    id                  BIGSERIAL PRIMARY KEY,
    enabled             BOOLEAN NOT NULL DEFAULT FALSE,
    smtp_host           VARCHAR(255) NOT NULL DEFAULT 'smtp.gmail.com',
    smtp_port           INTEGER NOT NULL DEFAULT 587,
    smtp_username       VARCHAR(150),
    smtp_password       VARCHAR(255),
    from_address        VARCHAR(150),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_by_user_id  BIGINT REFERENCES users(id)
);

-- ============ 9. DATOS SEMILLA MINIMOS ============

INSERT INTO roles (name) VALUES ('ADMIN') ON CONFLICT (name) DO NOTHING;
INSERT INTO roles (name) VALUES ('CLIENT') ON CONFLICT (name) DO NOTHING;
INSERT INTO roles (name) VALUES ('PROVIDER') ON CONFLICT (name) DO NOTHING;

INSERT INTO platform_config (platform_name, legal_name, contact_email, contact_phone,
                              primary_color, secondary_color, welcome_message, footer_text)
SELECT 'NexJob', 'NexJob Plataforma de Servicios S.A. de C.V.', 'contacto@nexjob-demo.com', '5555550000',
       '#155DEA', '#0F172A',
       'Encuentra al prestador de servicios ideal para tu hogar',
       'NexJob - Todos los derechos reservados'
WHERE NOT EXISTS (SELECT 1 FROM platform_config);

INSERT INTO email_config (enabled, smtp_host, smtp_port)
SELECT FALSE, 'smtp.gmail.com', 587
WHERE NOT EXISTS (SELECT 1 FROM email_config);
