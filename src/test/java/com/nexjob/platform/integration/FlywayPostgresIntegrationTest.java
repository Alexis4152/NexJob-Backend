package com.nexjob.platform.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba de integracion real con PostgreSQL 16 (via Testcontainers) que valida que las
 * migraciones Flyway V1..V4 se aplican sin errores sobre una base de datos limpia y crean las
 * tablas/columnas clave de seguridad, chat con fotos y consultas previas.
 */
@Testcontainers(disabledWithoutDocker = true)
class FlywayPostgresIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("nexjob_test")
            .withUsername("postgres")
            .withPassword("postgres");

    @Test
    @DisplayName("Flyway V1..V4 se aplica limpiamente en PostgreSQL 16 creando refresh_tokens, attachment_url y provider_inquiries")
    void flywayMigrationsShouldApplyCleanly() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .load();

        var result = flyway.migrate();
        assertThat(result.migrationsExecuted).isGreaterThanOrEqualTo(4);

        try (Connection conn = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             Statement stmt = conn.createStatement()) {

            assertTableExists(stmt, "refresh_tokens");
            assertTableExists(stmt, "provider_inquiries");

            try (ResultSet rs = stmt.executeQuery(
                    "SELECT column_name FROM information_schema.columns " +
                    "WHERE table_name = 'booking_messages' AND column_name = 'attachment_url'")) {
                assertThat(rs.next()).isTrue();
            }
        }
    }

    private static void assertTableExists(Statement stmt, String tableName) throws Exception {
        try (ResultSet rs = stmt.executeQuery(
                "SELECT to_regclass('public." + tableName + "')")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1)).isEqualTo(tableName);
        }
    }
}
