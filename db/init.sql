-- ============================================================
-- NexJob - Script Maestro de Inicializacion y Migracion (PostgreSQL 14+)
-- Consolida el esquema base (01_schema.sql), datos semilla (02_seed.sql) y
-- todas las migraciones incrementales (03 a 26).
-- 100% Idempotente: puede ejecutarse sobre una BD vacia o una ya existente.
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

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS city VARCHAR(100),
    ADD COLUMN IF NOT EXISTS postal_code VARCHAR(5),
    ADD COLUMN IF NOT EXISTS age INTEGER,
    ADD COLUMN IF NOT EXISTS profile_image_url VARCHAR(255),
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE;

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

ALTER TABLE password_reset_tokens
    ADD COLUMN IF NOT EXISTS attempts INTEGER NOT NULL DEFAULT 0;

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

ALTER TABLE categories
    ADD COLUMN IF NOT EXISTS intake_fields_json TEXT;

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
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id      BIGINT REFERENCES users(id),
    updated_at              TIMESTAMP,
    updated_by_user_id      BIGINT REFERENCES users(id),
    deleted_at              TIMESTAMP,
    deleted_by_user_id      BIGINT REFERENCES users(id)
);

ALTER TABLE provider_profiles ALTER COLUMN city DROP NOT NULL;

ALTER TABLE provider_profiles
    ADD COLUMN IF NOT EXISTS postal_code VARCHAR(10),
    ADD COLUMN IF NOT EXISTS latitude NUMERIC(9,6),
    ADD COLUMN IF NOT EXISTS longitude NUMERIC(9,6),
    ADD COLUMN IF NOT EXISTS service_days VARCHAR(20),
    ADD COLUMN IF NOT EXISTS service_hours VARCHAR(20),
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS phone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS profile_complete BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS curp VARCHAR(18),
    ADD COLUMN IF NOT EXISTS ine_front_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS ine_back_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS address_proof_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS kyc_status VARCHAR(20) NOT NULL DEFAULT 'NO_ENVIADO',
    ADD COLUMN IF NOT EXISTS kyc_rejection_reason VARCHAR(500),
    ADD COLUMN IF NOT EXISTS kyc_submitted_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS kyc_reviewed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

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

-- ============ 5. SERVICIOS OFRECIDOS ============

CREATE TABLE IF NOT EXISTS service_offerings (
    id                          BIGSERIAL PRIMARY KEY,
    provider_profile_id         BIGINT NOT NULL REFERENCES provider_profiles(id),
    category_id                 BIGINT NOT NULL REFERENCES categories(id),
    title                       VARCHAR(200) NOT NULL,
    description                 VARCHAR(2000),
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

ALTER TABLE service_offerings
    ADD COLUMN IF NOT EXISTS estimated_duration_unit VARCHAR(20) NOT NULL DEFAULT 'MINUTOS',
    ADD COLUMN IF NOT EXISTS at_client_location BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS includes_description VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS excludes_description VARCHAR(1000);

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
    id                      BIGSERIAL PRIMARY KEY,
    folio                   VARCHAR(30) NOT NULL UNIQUE,
    client_id               BIGINT NOT NULL REFERENCES users(id),
    provider_profile_id     BIGINT NOT NULL REFERENCES provider_profiles(id),
    service_offering_id     BIGINT NOT NULL REFERENCES service_offerings(id),
    agreed_price            NUMERIC(12,2) NOT NULL CHECK (agreed_price >= 0),
    description             VARCHAR(1000),
    address_line            VARCHAR(255),
    city                    VARCHAR(100),
    reference_image_url     VARCHAR(500),
    quote_items_json        TEXT,
    quote_note              VARCHAR(1000),
    quote_total             NUMERIC(12,2),
    quote_sent_at           TIMESTAMP,
    estimated_delivery_date DATE,
    scheduled_at            TIMESTAMP,
    status                  VARCHAR(20) NOT NULL DEFAULT 'SOLICITADO',
    payment_method          VARCHAR(20) NOT NULL,
    urgency                 VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADO',
    cancelled_reason        VARCHAR(500),
    is_active               BOOLEAN NOT NULL DEFAULT TRUE,
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by_user_id      BIGINT REFERENCES users(id),
    updated_at              TIMESTAMP,
    updated_by_user_id      BIGINT REFERENCES users(id),
    deleted_at              TIMESTAMP,
    deleted_by_user_id      BIGINT REFERENCES users(id)
);

ALTER TABLE bookings ALTER COLUMN address_line DROP NOT NULL;
ALTER TABLE bookings ALTER COLUMN city DROP NOT NULL;
ALTER TABLE bookings ALTER COLUMN scheduled_at DROP NOT NULL;

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS urgency VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADO',
    ADD COLUMN IF NOT EXISTS reference_image_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS quote_items_json TEXT,
    ADD COLUMN IF NOT EXISTS quote_note VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS quote_total NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS quote_sent_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS estimated_delivery_date DATE,
    ADD COLUMN IF NOT EXISTS requires_onsite_visit BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS extra_charge_amount NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS extra_charge_reason VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS extra_charge_status VARCHAR(20) NOT NULL DEFAULT 'NINGUNO',
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_status_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_status_check
    CHECK (status IN ('SOLICITADO','COTIZADO','COTIZACION_ACEPTADA','ACEPTADO','EN_PROCESO','CONCLUIDO','APROBADO','RECHAZADO','CANCELADO'));

ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_payment_method_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_payment_method_check
    CHECK (payment_method IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA'));

ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_urgency_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_urgency_check
    CHECK (urgency IN ('URGENTE','PRONTO','PROGRAMADO'));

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
    method              VARCHAR(20) NOT NULL,
    amount              NUMERIC(12,2) NOT NULL CHECK (amount >= 0),
    status              VARCHAR(20) NOT NULL CHECK (status IN ('PENDIENTE','LIBERADO','RECHAZADO')),
    card_last4          VARCHAR(4),
    proof_url           VARCHAR(500),
    transaction_id      VARCHAR(60),
    released_at         TIMESTAMP,
    released_by_user_id BIGINT REFERENCES users(id),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);

ALTER TABLE payments ADD COLUMN IF NOT EXISTS proof_url VARCHAR(500);
ALTER TABLE payments DROP CONSTRAINT IF EXISTS payments_method_check;
ALTER TABLE payments ADD CONSTRAINT payments_method_check
    CHECK (method IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA'));

CREATE INDEX IF NOT EXISTS idx_payments_booking_id ON payments(booking_id);

CREATE TABLE IF NOT EXISTS reviews (
    id                      BIGSERIAL PRIMARY KEY,
    booking_id              BIGINT NOT NULL UNIQUE REFERENCES bookings(id),
    client_id               BIGINT NOT NULL REFERENCES users(id),
    provider_profile_id     BIGINT NOT NULL REFERENCES provider_profiles(id),
    rating                  INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment                 VARCHAR(1000),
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

ALTER TABLE quote_requests
    ADD COLUMN IF NOT EXISTS postal_code VARCHAR(5),
    ADD COLUMN IF NOT EXISTS latitude NUMERIC(9,6),
    ADD COLUMN IF NOT EXISTS longitude NUMERIC(9,6);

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
    status                  VARCHAR(20) NOT NULL DEFAULT 'ENVIADA' CHECK (status IN ('ENVIADA','ELEGIDA','DESCARTADA')),
    created_at              TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE (quote_request_id, provider_profile_id)
);
CREATE INDEX IF NOT EXISTS idx_quotes_quote_request_id ON quotes(quote_request_id);

-- ============ 8. NOTIFICACIONES, SOPORTE, ANALITICA Y CODIGOS POSTALES ============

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
    contact_email       VARCHAR(150) NOT NULL,
    subject             VARCHAR(200) NOT NULL,
    category            VARCHAR(30) NOT NULL CHECK (category IN ('PROBLEMA_TECNICO','QUEJA_SERVICIO','SUGERENCIA','OTRO')),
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

-- ============================================================
-- 9. DATOS SEMILLA (DEMO)
-- Password admin: Admin123!   |   Password cliente/prestadores demo: Cliente123!
-- ============================================================

INSERT INTO roles (name) VALUES ('ADMIN') ON CONFLICT (name) DO NOTHING;
INSERT INTO roles (name) VALUES ('CLIENT') ON CONFLICT (name) DO NOTHING;
INSERT INTO roles (name) VALUES ('PROVIDER') ON CONFLICT (name) DO NOTHING;

INSERT INTO users (email, password_hash, first_name, last_name, phone, role_id, is_active)
SELECT 'admin@nexjob-demo.com', '$2b$10$nwHCWxjudXLk2xshHHyrpeyPamrIJ/TVxRCWEYHETsAcYf.koWqCO',
       'Admin', 'NexJob', '5555550100', r.id, TRUE
FROM roles r WHERE r.name = 'ADMIN'
AND NOT EXISTS (SELECT 1 FROM users WHERE email = 'admin@nexjob-demo.com');

INSERT INTO users (email, password_hash, first_name, last_name, phone, role_id, is_active)
SELECT 'cliente@demo.com', '$2b$10$1H9H17NH8WIGTbIVRurtQeXxVeCWExR0PNJCwCPHmJginz/g7K4fG',
       'Ana', 'Gonzalez', '5555550200', r.id, TRUE
FROM roles r WHERE r.name = 'CLIENT'
AND NOT EXISTS (SELECT 1 FROM users WHERE email = 'cliente@demo.com');

INSERT INTO users (email, password_hash, first_name, last_name, phone, role_id, is_active)
SELECT v.email, '$2b$10$1H9H17NH8WIGTbIVRurtQeXxVeCWExR0PNJCwCPHmJginz/g7K4fG', v.first_name, v.last_name, v.phone, r.id, TRUE
FROM (VALUES
 ('carpinteria@demo.com', 'Juan', 'Perez', '5555550301'),
 ('plomeria@demo.com', 'Maria', 'Lopez', '5555550302'),
 ('electricidad@demo.com', 'Carlos', 'Ruiz', '5555550303'),
 ('limpieza@demo.com', 'Rosa', 'Martinez', '5555550304')
) AS v(email, first_name, last_name, phone)
JOIN roles r ON r.name = 'PROVIDER'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE email = v.email);

INSERT INTO categories (name, slug, description, icon) VALUES
 ('Carpinteria', 'carpinteria', 'Muebles a medida, closets, puertas y reparaciones en madera', '🪚'),
 ('Plomeria', 'plomeria', 'Fugas, instalaciones y mantenimiento hidraulico', '🚰'),
 ('Electricidad', 'electricidad', 'Instalaciones electricas, cortos y mantenimiento', '💡'),
 ('Limpieza del hogar', 'limpieza-del-hogar', 'Limpieza profunda y de mantenimiento para el hogar', '🧹'),
 ('Jardineria', 'jardineria', 'Poda, diseno y mantenimiento de jardines', '🌿'),
 ('Pintura', 'pintura', 'Pintura de interiores, exteriores y acabados', '🎨'),
 ('Albanileria', 'albanileria', 'Construccion, remodelacion y acabados', '🧱'),
 ('Cerrajeria', 'cerrajeria', 'Apertura, cambio y reparacion de cerraduras', '🔑'),
 ('Aire acondicionado', 'aire-acondicionado', 'Instalacion y mantenimiento de clima y refrigeracion', '❄️'),
 ('Mudanzas y fletes', 'mudanzas-y-fletes', 'Mudanzas locales, fletes y transporte de muebles', '🚚'),
 ('Belleza y estetica', 'belleza-y-estetica', 'Peluqueria, manicure y servicios de estetica a domicilio', '💇'),
 ('Tecnologia y soporte', 'tecnologia-y-soporte', 'Soporte tecnico, reparacion de equipos y redes', '💻'),
 ('Clases particulares', 'clases-particulares', 'Clases y asesorias academicas personalizadas', '📚'),
 ('Mecanica automotriz', 'mecanica-automotriz', 'Reparacion y mantenimiento de autos y motocicletas', '🚗'),
 ('Fotografia y video', 'fotografia-y-video', 'Cobertura fotografica y de video para eventos y proyectos', '📷'),
 ('Eventos y catering', 'eventos-y-catering', 'Organizacion de eventos, banquetes y servicio de catering', '🎉'),
 ('Cuidado de mascotas', 'cuidado-de-mascotas', 'Paseo, cuidado y estetica para mascotas', '🐾'),
 ('Ninera y cuidado de personas', 'ninera-y-cuidado-de-personas', 'Cuidado de ninos, adultos mayores y personas dependientes', '🍼'),
 ('Fumigacion y control de plagas', 'fumigacion-y-control-de-plagas', 'Control y eliminacion de plagas en el hogar y negocios', '🐜'),
 ('Diseno grafico', 'diseno-grafico', 'Diseno de marca, publicidad y material grafico', '🎨')
ON CONFLICT (slug) DO NOTHING;

UPDATE categories SET intake_fields_json = '[
  {"id":"furnitureType","label":"Tipo de mueble","type":"SELECT","options":["Mesa","Closet","Puerta","Repisa","Otro"]},
  {"id":"woodType","label":"Tipo de madera","type":"SELECT","options":["Encino","Pino","MDF / aglomerado","No estoy seguro, pide sugerencia"]},
  {"id":"dimensions","label":"Medidas aproximadas","type":"DIMENSIONS","options":null},
  {"id":"finish","label":"Acabado o color","type":"SELECT","options":["Natural (barniz transparente)","Barniz oscuro","Pintado","Sin definir"]}
]' WHERE slug = 'carpinteria' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"problemType","label":"Tipo de problema","type":"SELECT","options":["Fuga de agua","Instalacion nueva","Destape de tuberia","Mantenimiento"]},
  {"id":"zone","label":"Zona afectada","type":"SELECT","options":["Cocina","Bano","Patio / azotea","Otro"]},
  {"id":"waterNow","label":"Hay agua acumulada o goteando ahora mismo","type":"CHECKBOX","options":null}
]' WHERE slug = 'plomeria' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"place","label":"Tipo de espacio","type":"SELECT","options":["Interior","Exterior","Ambos"]},
  {"id":"area","label":"Metros cuadrados aproximados","type":"NUMBER","options":null},
  {"id":"color","label":"Color deseado","type":"TEXT","options":null}
]' WHERE slug = 'pintura' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"serviceKind","label":"Tipo de servicio requerido","type":"SELECT","options":["Instalación de equipo nuevo","Desinstalación y reinstalación","Mantenimiento / limpieza","Reparación / revisión","Otro"]},
  {"id":"electricalReady","label":"¿Ya cuentas con preparación eléctrica (cableado y pastilla térmica dedicada) junto a donde irá el equipo?","type":"SELECT","options":["Sí, ya está lista junto al punto de instalación","No, requiero que el técnico la cotice e instale","No estoy seguro, necesito que el técnico lo revise en sitio"]},
  {"id":"installLocation","label":"¿Dónde se instalará la unidad exterior (compresor)?","type":"SELECT","options":["Planta baja / patio","Segundo piso / balcón","Azotea","Fachada en altura (requiere escalera larga)"]}
]' WHERE slug = 'aire-acondicionado' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"workType","label":"Tipo de trabajo de albañilería","type":"SELECT","options":["Construcción de muro o firme","Aplanado / repellado","Colocación de piso o azulejo","Reparación de humedad o grietas","Demolición y retiro de escombro","Otro"]},
  {"id":"materialsProvided","label":"¿Quién proporciona los materiales de construcción?","type":"SELECT","options":["Ya cuento con el material en el domicilio","Deseo que el prestador cotice mano de obra + material","Necesito que el prestador evalúe primero en una visita"]},
  {"id":"accessLevel","label":"Acceso al área de trabajo","type":"SELECT","options":["Planta baja con acceso directo","Piso superior por escaleras","Piso superior con elevador de carga"]}
]' WHERE slug = 'albanileria' AND intake_fields_json IS NULL;

UPDATE categories SET intake_fields_json = '[
  {"id":"issueType","label":"Trabajo eléctrico requerido","type":"SELECT","options":["Instalación de centro de carga / pastillas","Cableado nuevo para equipo pesado (minisplit, bomba, estufa)","Corto circuito / falla eléctrica","Instalación de contactos, apagadores o lámparas","Otro"]},
  {"id":"hasMaterial","label":"¿Ya cuentas con el material eléctrico (cable, pastillas, contactos)?","type":"SELECT","options":["Sí, ya tengo todo el material","No, deseo que el prestador lo incluya / cotice","No estoy seguro qué calibre o piezas necesito"]}
]' WHERE slug = 'electricidad' AND intake_fields_json IS NULL;

INSERT INTO provider_profiles (user_id, business_name, bio, years_experience, city, is_verified, kyc_status)
SELECT u.id, v.business_name, v.bio, v.years_experience, v.city, TRUE, 'APROBADO'
FROM (VALUES
 ('carpinteria@demo.com', 'Carpinteria Perez', 'Especialistas en muebles a medida, closets e instalacion de puertas con mas de 8 anos de experiencia.', 8, 'Ciudad de Mexico'),
 ('plomeria@demo.com', 'Plomeria Express', 'Servicio de plomeria rapido y confiable para el hogar: fugas, instalaciones y mantenimiento.', 5, 'Guadalajara'),
 ('electricidad@demo.com', 'Electricidad Ruiz', 'Instalaciones electricas seguras y certificadas, mantenimiento residencial y comercial.', 10, 'Ciudad de Mexico'),
 ('limpieza@demo.com', 'Limpieza Total Martinez', 'Limpieza profunda y de mantenimiento para casas y departamentos, equipo propio.', 4, 'Monterrey')
) AS v(email, business_name, bio, years_experience, city)
JOIN users u ON u.email = v.email
WHERE NOT EXISTS (SELECT 1 FROM provider_profiles pp WHERE pp.user_id = u.id);

UPDATE provider_profiles SET latitude = 19.432608, longitude = -99.133209 WHERE latitude IS NULL AND city ILIKE 'Ciudad de Mexico';
UPDATE provider_profiles SET latitude = 20.659699, longitude = -103.349609 WHERE latitude IS NULL AND city ILIKE 'Guadalajara';
UPDATE provider_profiles SET latitude = 25.686613, longitude = -100.316116 WHERE latitude IS NULL AND city ILIKE 'Monterrey';

INSERT INTO provider_categories (provider_profile_id, category_id)
SELECT pp.id, c.id
FROM provider_profiles pp
JOIN users u ON u.id = pp.user_id
JOIN categories c ON (
    (u.email = 'carpinteria@demo.com' AND c.slug = 'carpinteria') OR
    (u.email = 'plomeria@demo.com' AND c.slug = 'plomeria') OR
    (u.email = 'electricidad@demo.com' AND c.slug = 'electricidad') OR
    (u.email = 'electricidad@demo.com' AND c.slug = 'aire-acondicionado') OR
    (u.email = 'limpieza@demo.com' AND c.slug = 'limpieza-del-hogar')
)
ON CONFLICT DO NOTHING;

INSERT INTO service_offerings (provider_profile_id, category_id, title, description, price, price_type, estimated_duration_value)
SELECT pp.id, c.id, v.title, v.description, v.price, v.price_type, v.duration
FROM (VALUES
 ('carpinteria@demo.com', 'carpinteria', 'Instalacion de closet a medida',
  'Diseno, fabricacion e instalacion de closet a medida segun el espacio disponible.', 4500.00, 'COTIZACION', 480),
 ('carpinteria@demo.com', 'carpinteria', 'Reparacion de puertas y ventanas',
  'Ajuste, cambio de bisagras y reparacion general de puertas y ventanas de madera.', 350.00, 'POR_HORA', 60),
 ('plomeria@demo.com', 'plomeria', 'Reparacion de fugas de agua',
  'Deteccion y reparacion de fugas en tuberia, llaves y conexiones.', 400.00, 'POR_HORA', 60),
 ('plomeria@demo.com', 'plomeria', 'Instalacion de calentador de agua',
  'Instalacion completa de calentador de paso o de deposito.', 1200.00, 'FIJO', 120),
 ('electricidad@demo.com', 'electricidad', 'Revision e instalacion electrica residencial',
  'Diagnostico de cortos, cambio de contactos, apagadores e instalacion de circuitos.', 450.00, 'POR_HORA', 60),
 ('electricidad@demo.com', 'aire-acondicionado', 'Instalacion de minisplit',
  'Instalacion de equipo de aire acondicionado tipo minisplit, incluye materiales basicos.', 2200.00, 'FIJO', 180),
 ('limpieza@demo.com', 'limpieza-del-hogar', 'Limpieza profunda de casa habitacion',
  'Limpieza profunda de cocina, banos, recamaras y areas comunes.', 900.00, 'FIJO', 240)
) AS v(email, category_slug, title, description, price, price_type, duration)
JOIN users u ON u.email = v.email
JOIN provider_profiles pp ON pp.user_id = u.id
JOIN categories c ON c.slug = v.category_slug
WHERE NOT EXISTS (
    SELECT 1 FROM service_offerings so WHERE so.provider_profile_id = pp.id AND so.title = v.title
);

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

-- ============================================================
-- 10. MIGRACIONES INCREMENTALES MARKETPLACE PRO (FASES 1 A 5)
-- ============================================================

ALTER TABLE provider_profiles
    ADD COLUMN IF NOT EXISTS clabe VARCHAR(18),
    ADD COLUMN IF NOT EXISTS bank_name VARCHAR(80);

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS scheduled_end_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS dispute_reason VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS dispute_evidence_url VARCHAR(500),
    ADD COLUMN IF NOT EXISTS dispute_resolution_note VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS disputed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS dispute_resolved_at TIMESTAMP;

ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_status_check;
ALTER TABLE bookings ADD CONSTRAINT bookings_status_check
    CHECK (status IN ('SOLICITADO','COTIZADO','COTIZACION_ACEPTADA','ACEPTADO','EN_PROCESO','CONCLUIDO','EN_DISPUTA','APROBADO','RECHAZADO','CANCELADO'));

CREATE TABLE IF NOT EXISTS provider_time_off (
    id                  BIGSERIAL PRIMARY KEY,
    provider_profile_id BIGINT NOT NULL REFERENCES provider_profiles(id),
    start_at            TIMESTAMP NOT NULL,
    end_at              TIMESTAMP NOT NULL,
    reason              VARCHAR(255),
    created_at          TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_provider_time_off_provider_range ON provider_time_off(provider_profile_id, start_at, end_at);

ALTER TABLE booking_evidences
    ADD COLUMN IF NOT EXISTS stage VARCHAR(20) DEFAULT 'DESPUES';

ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS commission_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS provider_net_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN IF NOT EXISTS payout_reference VARCHAR(80);

ALTER TABLE reviews
    ADD COLUMN IF NOT EXISTS provider_reply VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS provider_replied_at TIMESTAMP;

ALTER TABLE support_tickets
    ADD COLUMN IF NOT EXISTS booking_id BIGINT REFERENCES bookings(id);

ALTER TABLE support_tickets DROP CONSTRAINT IF EXISTS support_tickets_category_check;
ALTER TABLE support_tickets ADD CONSTRAINT support_tickets_category_check
    CHECK (category IN ('PROBLEMA_TECNICO','QUEJA_SERVICIO','DISPUTA_CONTRATACION','SUGERENCIA','OTRO'));

ALTER TABLE platform_config
    ADD COLUMN IF NOT EXISTS commission_percent NUMERIC(5,2) NOT NULL DEFAULT 12.00,
    ADD COLUMN IF NOT EXISTS onsite_visit_fee NUMERIC(12,2) NOT NULL DEFAULT 200.00;

-- ============================================================
-- 11. COTIZADOR INTELIGENTE, CATALOGO FRECUENTE Y VISITA PREVIA
-- ============================================================

ALTER TABLE bookings
    ADD COLUMN IF NOT EXISTS onsite_visit_proposed_by VARCHAR(20),
    ADD COLUMN IF NOT EXISTS diagnostic_visit_fee NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS diagnostic_fee_deductible BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS estimated_min_price NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS estimated_max_price NUMERIC(12,2),
    ADD COLUMN IF NOT EXISTS onsite_visit_notes VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS intake_answers_json TEXT,
    ADD COLUMN IF NOT EXISTS proposed_scheduled_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS proposed_scheduled_end_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS reschedule_reason VARCHAR(1000),
    ADD COLUMN IF NOT EXISTS reschedule_status VARCHAR(20) NOT NULL DEFAULT 'NINGUNO',
    ADD COLUMN IF NOT EXISTS reschedule_requested_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS reschedule_response_note VARCHAR(500),
    ADD COLUMN IF NOT EXISTS quote_revision_note VARCHAR(500),
    ADD COLUMN IF NOT EXISTS quote_version INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS onsite_visit_status VARCHAR(30) NOT NULL DEFAULT 'NINGUNA',
    ADD COLUMN IF NOT EXISTS onsite_visit_proposed_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS onsite_visit_response_note VARCHAR(500);

UPDATE bookings
SET onsite_visit_status = 'PENDIENTE_CLIENTE',
    onsite_visit_proposed_at = COALESCE(onsite_visit_proposed_at, scheduled_at)
WHERE requires_onsite_visit = TRUE
  AND onsite_visit_proposed_by = 'PROVIDER'
  AND status = 'SOLICITADO'
  AND onsite_visit_status = 'NINGUNA';

UPDATE bookings
SET onsite_visit_status = 'PENDIENTE_PRESTADOR',
    onsite_visit_proposed_at = COALESCE(onsite_visit_proposed_at, scheduled_at)
WHERE requires_onsite_visit = TRUE
  AND (onsite_visit_proposed_by IS NULL OR onsite_visit_proposed_by = 'CLIENT')
  AND status = 'SOLICITADO'
  AND onsite_visit_status = 'NINGUNA';

UPDATE bookings
SET onsite_visit_status = 'CONFIRMADA'
WHERE requires_onsite_visit = TRUE
  AND status <> 'SOLICITADO'
  AND onsite_visit_status = 'NINGUNA';

-- Reparacion idempotente UTF-8 en categorias con preguntas corruptas (???, mojibake o U+FFFD)
UPDATE categories SET intake_fields_json = '[
  {"id":"serviceKind","label":"Tipo de servicio requerido","type":"SELECT","options":["Instalación de equipo nuevo","Desinstalación y reinstalación","Mantenimiento / limpieza","Reparación / revisión","Otro"]},
  {"id":"electricalReady","label":"¿Ya cuentas con preparación eléctrica (cableado y pastilla térmica dedicada) junto a donde irá el equipo?","type":"SELECT","options":["Sí, ya está lista junto al punto de instalación","No, requiero que el técnico la cotice e instale","No estoy seguro, necesito que el técnico lo revise en sitio"]},
  {"id":"installLocation","label":"¿Dónde se instalará la unidad exterior (compresor)?","type":"SELECT","options":["Planta baja / patio","Segundo piso / balcón","Azotea","Fachada en altura (requiere escalera larga)"]}
]'
WHERE slug = 'aire-acondicionado'
  AND (
    intake_fields_json LIKE '%??%'
    OR intake_fields_json LIKE '%?Ya cuentas%'
    OR intake_fields_json LIKE '%?Donde%'
    OR intake_fields_json LIKE '%Â¿%'
    OR intake_fields_json LIKE '%ï¿½%'
    OR intake_fields_json LIKE '%' || chr(65533) || '%'
  );

UPDATE categories SET intake_fields_json = '[
  {"id":"workType","label":"Tipo de trabajo de albañilería","type":"SELECT","options":["Construcción de muro o firme","Aplanado / repellado","Colocación de piso o azulejo","Reparación de humedad o grietas","Demolición y retiro de escombro","Otro"]},
  {"id":"materialsProvided","label":"¿Quién proporciona los materiales de construcción?","type":"SELECT","options":["Ya cuento con el material en el domicilio","Deseo que el prestador cotice mano de obra + material","Necesito que el prestador evalúe primero en una visita"]},
  {"id":"accessLevel","label":"Acceso al área de trabajo","type":"SELECT","options":["Planta baja con acceso directo","Piso superior por escaleras","Piso superior con elevador de carga"]}
]'
WHERE slug = 'albanileria'
  AND (
    intake_fields_json LIKE '%??%'
    OR intake_fields_json LIKE '%?Quien%'
    OR intake_fields_json LIKE '%Â¿%'
    OR intake_fields_json LIKE '%ï¿½%'
    OR intake_fields_json LIKE '%' || chr(65533) || '%'
  );

UPDATE categories SET intake_fields_json = '[
  {"id":"issueType","label":"Trabajo eléctrico requerido","type":"SELECT","options":["Instalación de centro de carga / pastillas","Cableado nuevo para equipo pesado (minisplit, bomba, estufa)","Corto circuito / falla eléctrica","Instalación de contactos, apagadores o lámparas","Otro"]},
  {"id":"hasMaterial","label":"¿Ya cuentas con el material eléctrico (cable, pastillas, contactos)?","type":"SELECT","options":["Sí, ya tengo todo el material","No, deseo que el prestador lo incluya / cotice","No estoy seguro qué calibre o piezas necesito"]}
]'
WHERE slug = 'electricidad'
  AND (
    intake_fields_json LIKE '%??%'
    OR intake_fields_json LIKE '%?Ya cuentas%'
    OR intake_fields_json LIKE '%Â¿%'
    OR intake_fields_json LIKE '%ï¿½%'
    OR intake_fields_json LIKE '%' || chr(65533) || '%'
  );

UPDATE service_offerings
SET includes_description = 'Mano de obra de instalación básica, perforación estándar en muro de tabique/ladrillo, montaje de evaporadora y condensadora, conexión con kit básico del equipo (hasta 3 metros) y vacío del sistema.',
    excludes_description = 'Instalación eléctrica desde centro de carga, pastilla termomagnética dedicada, cableado adicional, tubería extra de cobre, soporte/ménsulas especiales o maniobras en alturas mayores a 3 metros.'
WHERE title = 'Instalacion de minisplit'
  AND (
    includes_description LIKE '%??%'
    OR includes_description LIKE '%Ã%'
    OR includes_description LIKE '%' || chr(65533) || '%'
    OR excludes_description LIKE '%??%'
    OR excludes_description LIKE '%Ã%'
    OR excludes_description LIKE '%' || chr(65533) || '%'
  );

ALTER TABLE quote_requests
    ADD COLUMN IF NOT EXISTS requires_onsite_visit BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS intake_answers_json TEXT,
    ADD COLUMN IF NOT EXISTS reference_image_url VARCHAR(500);

ALTER TABLE quotes
    ADD COLUMN IF NOT EXISTS includes_materials BOOLEAN NOT NULL DEFAULT TRUE;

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
CREATE INDEX IF NOT EXISTS idx_provider_quote_catalog_provider_id
    ON provider_quote_catalog_items(provider_profile_id);

INSERT INTO provider_quote_catalog_items (provider_profile_id, category_id, concept, default_quantity, unit, unit_cost, item_type)
SELECT pp.id, c.id, v.concept, v.qty, v.unit, v.cost, v.item_type
FROM (VALUES
 ('electricidad@demo.com', 'electricidad', 'Cable THW Cal. 12 Indiana (100% cobre)', 10.00, 'metro', 24.00, 'MATERIAL'),
 ('electricidad@demo.com', 'electricidad', 'Pastilla termomagnetica Square D 20A', 1.00, 'pieza', 185.00, 'MATERIAL'),
 ('electricidad@demo.com', 'electricidad', 'Centro de carga QOD 2 polos', 1.00, 'pieza', 390.00, 'MATERIAL'),
 ('electricidad@demo.com', 'electricidad', 'Mano de obra por salida electrica', 1.00, 'salida', 350.00, 'MANO_DE_OBRA'),
 ('carpinteria@demo.com', 'carpinteria', 'Hoja MDF enchapado encino 16mm', 1.00, 'hoja', 1180.00, 'MATERIAL'),
 ('carpinteria@demo.com', 'carpinteria', 'Juego correderas telescopicas cierre suave', 1.00, 'par', 220.00, 'MATERIAL'),
 ('carpinteria@demo.com', 'carpinteria', 'Mano de obra armado y barnizado', 1.00, 'servicio', 1800.00, 'MANO_DE_OBRA')
) AS v(email, category_slug, concept, qty, unit, cost, item_type)
JOIN users u ON u.email = v.email
JOIN provider_profiles pp ON pp.user_id = u.id
JOIN categories c ON c.slug = v.category_slug
WHERE NOT EXISTS (
    SELECT 1 FROM provider_quote_catalog_items pq
    WHERE pq.provider_profile_id = pp.id AND pq.concept = v.concept
);
