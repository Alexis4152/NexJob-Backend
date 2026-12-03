# NexJob Backend

API REST (Spring Boot 3.2.5 + Java 17 + PostgreSQL + JWT) para la plataforma que conecta
clientes con prestadores de servicio (carpinteros, plomeros, electricistas, etc.).

## Requisitos

- Java 17
- Maven
- PostgreSQL 14+ (local o via Docker Compose)

## 1. Base de datos (Opción A: Docker Compose rápido)

Desde la carpeta raíz del proyecto (`NexJob/`), levanta PostgreSQL 16 preconfigurado:

```bash
docker compose up -d
```

## 1. Base de datos (Opción B: PostgreSQL local)

Crea manualmente una base de datos llamada `nexjob` en tu PostgreSQL local:

```sql
CREATE DATABASE nexjob;
```

Al arrancar el backend, `DatabaseSchemaInitializer` ejecuta automáticamente `db/init.sql` (que consolida el esquema base, datos semilla y las 26 migraciones de forma idempotente). Si prefieres ejecutarlo manualmente:

```bash
psql -U postgres -d nexjob -f db/init.sql
```

*(Opcional)* Para cargar el catálogo de códigos postales de México (144,655 registros de SEPOMEX/GeoNames):

```bash
psql -U postgres -d nexjob -f db/06_postal_codes.sql
```

## 2. Variables de entorno (opcional)

Por defecto `application.properties` usa:

- `DB_URL=jdbc:postgresql://localhost:5432/nexjob`
- `DB_USERNAME=postgres`
- `DB_PASSWORD=12345`
- Puerto del backend: `8082`
- CORS permitido: `http://localhost:5175,http://localhost:3000`

Puedes sobreescribir con variables de entorno (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_JWT_SECRET`, `APP_CORS_ALLOWED_ORIGINS`, etc.).

## 3. Levantar el backend y ejecutar pruebas

```bash
# Levantar servidor en http://localhost:8082
mvn spring-boot:run

# Ejecutar suite de pruebas unitarias (JUnit 5 + Mockito + AssertJ)
mvn test
```

## Cuentas demo

| Rol       | Correo                     | Password      |
|-----------|----------------------------|---------------|
| ADMIN     | admin@nexjob-demo.com      | Admin123!     |
| CLIENT    | cliente@demo.com           | Cliente123!   |
| PROVIDER  | carpinteria@demo.com       | Cliente123!   |
| PROVIDER  | plomeria@demo.com          | Cliente123!   |
| PROVIDER  | electricidad@demo.com      | Cliente123!   |
| PROVIDER  | limpieza@demo.com          | Cliente123!   |

## Módulos principales

- Registro de clientes (`/api/auth/register`), de prestadores (`/api/auth/register-provider`) y login protegido con Rate Limiting (`/api/auth/login`)
- Catálogo público de categorías y búsqueda de prestadores con filtros y geolocalización (`/api/public/**`)
- Contratación de servicios de precio fijo/por hora o bajo cotización (`/api/bookings`)
- Solicitudes abiertas de cotización a múltiples prestadores cercanos (`/api/quote-requests`)
- Chat interno por contratación con filtro Anti-Bypass (`/api/bookings/{id}/messages`)
- Tablero Kanban del prestador y calendario de disponibilidad (`/api/provider/bookings`)
- Verificación de identidad KYC México (CURP, INE frente/reverso, comprobante) con URLs pre-firmadas HMAC-SHA256 y Gafete Digital de Seguridad con PIN de visita
- Subida de evidencias con validación de *magic bytes* y liberación de pago por el cliente
- Reseñas y calificación del prestador
- Módulo de ayuda / soporte (`/api/support/tickets`) y panel de administración (`/api/admin/**`)
