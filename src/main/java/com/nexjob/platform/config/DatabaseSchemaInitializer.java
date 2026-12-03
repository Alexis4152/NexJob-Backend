package com.nexjob.platform.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;

/**
 * Ejecuta el esquema maestro e incremental idempotente ({@code db/init.sql}) sobre el
 * {@link DataSource} justo cuando se inicializa, antes de que Hibernate valide el esquema con
 * {@code ddl-auto=validate}. Garantiza que tanto una base de datos vacia como una existente
 * con migraciones parciales arranquen sin fallos de validacion.
 */
@Configuration
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "false")
public class DatabaseSchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(DatabaseSchemaInitializer.class);

    @Bean
    public static BeanPostProcessor kycSchemaMigrationProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (bean instanceof DataSource dataSource) {
                    applyIncrementalMigrationsIfNeeded(dataSource);
                }
                return bean;
            }
        };
    }

    private static void applyIncrementalMigrationsIfNeeded(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            Path initScript = resolveInitSqlPath();
            if (initScript != null && Files.isRegularFile(initScript)) {
                String fullSql = Files.readString(initScript, StandardCharsets.UTF_8);
                stmt.execute(fullSql);
                log.info("Esquema de base de datos verificado/actualizado desde {}", initScript);
            } else {
                stmt.execute(fallbackIncrementalSql());
            }
        } catch (Exception ex) {
            log.warn("No se pudo aplicar auto-migracion del esquema al iniciar: {}", ex.getMessage());
        }
    }

    private static Path resolveInitSqlPath() {
        Path direct = Path.of("db", "init.sql");
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path fromRoot = Path.of("NexJob-Backend", "db", "init.sql");
        if (Files.isRegularFile(fromRoot)) {
            return fromRoot;
        }
        return null;
    }

    private static String fallbackIncrementalSql() {
        return """
                ALTER TABLE users
                    ADD COLUMN IF NOT EXISTS city VARCHAR(100),
                    ADD COLUMN IF NOT EXISTS postal_code VARCHAR(5),
                    ADD COLUMN IF NOT EXISTS age INTEGER,
                    ADD COLUMN IF NOT EXISTS profile_image_url VARCHAR(255),
                    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE;

                ALTER TABLE categories
                    ADD COLUMN IF NOT EXISTS intake_fields_json TEXT;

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

                CREATE INDEX IF NOT EXISTS idx_provider_profiles_lat_lng
                    ON provider_profiles(latitude, longitude)
                    WHERE latitude IS NOT NULL AND longitude IS NOT NULL;

                ALTER TABLE service_offerings
                    ADD COLUMN IF NOT EXISTS estimated_duration_unit VARCHAR(20) NOT NULL DEFAULT 'MINUTOS',
                    ADD COLUMN IF NOT EXISTS at_client_location BOOLEAN NOT NULL DEFAULT TRUE,
                    ADD COLUMN IF NOT EXISTS includes_description VARCHAR(1000),
                    ADD COLUMN IF NOT EXISTS excludes_description VARCHAR(1000);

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

                CREATE UNIQUE INDEX IF NOT EXISTS uq_bookings_provider_active_slot
                    ON bookings (provider_profile_id, scheduled_at)
                    WHERE scheduled_at IS NOT NULL
                      AND status NOT IN ('RECHAZADO', 'CANCELADO');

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
                """;
    }
}
