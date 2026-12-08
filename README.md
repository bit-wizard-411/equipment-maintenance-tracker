# Equipment Maintenance Tracker

[![CI](https://github.com/bit-wizard-411/equipment-maintenance-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/bit-wizard-411/equipment-maintenance-tracker/actions/workflows/ci.yml)

A full-stack demo for tracking equipment, technicians, maintenance work orders, and recurring
preventive-maintenance schedules. The backend is a Spring Boot REST API with JWT authentication
and role-based access control; the frontend is a dependency-free HTML/CSS/JavaScript single-page
app served by the same Spring Boot process.

## Tech stack

- Java 21
- Spring Boot 4.2 (Web MVC, Data JPA, Bean Validation, Security)
- JWT authentication (JJWT 0.12)
- File-based H2 database by default (no external database needed), MySQL 8 optional
- springdoc-openapi / Swagger UI
- Maven (wrapper included)

## Features

- CRUD REST API for equipment, technicians, maintenance records, and schedules
- Pagination, sorting, and filtering on every list endpoint
- JWT login with `ADMIN` and `TECHNICIAN` roles
- Role-based authorization:
  - **ADMIN** manages everything
  - **TECHNICIAN** can read everything and create/update work orders
- Due/overdue schedule endpoint for dashboards
- Demo data seeder (equipment, technicians, records, schedules, demo users)
- Swagger UI with bearer-token authorization
- Plain HTML/CSS/JS UI: dashboard, tables, filters, modal forms, role-aware actions

## Screenshots

Dashboard with due-soon schedules and recent work orders:

![Dashboard](docs/screenshots/dashboard.jpg)

Work orders with filters and role-aware actions:

![Work orders](docs/screenshots/work-orders.jpg)

## Prerequisites

- JDK 21+
- No database setup required — the app uses a file-based H2 database at `./data/maintenance_tracker`
- Optional: MySQL 8, if you prefer to run against a server database (see [Optional MySQL profile](#optional-mysql-profile))

## Configuration

All configuration is read from environment variables so no secrets are committed.

| Variable                  | Default                                              | Purpose                                  |
|---------------------------|------------------------------------------------------|------------------------------------------|
| `DB_URL`                  | `jdbc:h2:file:./data/maintenance_tracker`            | JDBC URL                                 |
| `DB_USERNAME`             | `sa`                                                 | Database user (H2 default)               |
| `DB_PASSWORD`             | *(empty)*                                            | Database password                        |
| `JWT_SECRET`              | dev-only fallback secret                             | HMAC signing key (32+ chars in prod)     |
| `JWT_EXPIRATION_MS`       | `86400000` (24h)                                     | Token lifetime in milliseconds           |
| `APP_SEED_ENABLED`        | `true`                                               | Seed demo data on startup                |
| `SEED_ADMIN_PASSWORD`     | `admin123`                                           | Password for the seeded `admin` user     |
| `SEED_TECHNICIAN_PASSWORD`| `tech123`                                            | Password for the seeded `tech` user      |

Only `JWT_SECRET` is worth overriding for local runs:

```powershell
$env:JWT_SECRET = "replace-with-a-long-random-production-secret"
.\mvnw.cmd spring-boot:run
```

Hibernate's `ddl-auto=update` creates/updates the tables from the entities on startup.

## Running

```bash
./mvnw spring-boot:run        # macOS/Linux
.\mvnw.cmd spring-boot:run     # Windows
```

Then open:

- App UI — <http://localhost:8080/>
- Swagger UI — <http://localhost:8080/swagger-ui.html>
- OpenAPI JSON — <http://localhost:8080/v3/api-docs>

The H2 database file is created under `./data` on first start and keeps demo data between
restarts. To start from a clean database, stop the app and delete the `data` folder.

### Optional MySQL profile

The MySQL driver is still on the classpath. To run against MySQL instead of H2, create the
database once and activate the `mysql` profile:

```sql
CREATE DATABASE maintenance_tracker;
```

```powershell
$env:DB_PASSWORD = "your-mysql-password"
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=mysql
```

The profile defaults to `jdbc:mysql://localhost:3306/maintenance_tracker?allowPublicKeyRetrieval=true&useSSL=false`
with user `root`; override `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` as needed.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=mysql   # macOS/Linux
java -jar target/maintenance-tracker-0.0.1-SNAPSHOT.jar --spring.profiles.active=mysql
```

### Demo accounts

When seeding is enabled and the user table is empty, the app creates:

| Username | Password   | Role       |
|----------|------------|------------|
| `admin`  | `admin123` | ADMIN      |
| `tech`   | `tech123`  | TECHNICIAN |

Override the passwords with `SEED_ADMIN_PASSWORD` / `SEED_TECHNICIAN_PASSWORD`, or disable
seeding with `APP_SEED_ENABLED=false`.

### Tests

```bash
./mvnw test
```

Tests run against an in-memory H2 database using the `test` profile, so no database setup is
needed. The suite covers the domain flow plus authentication and role-based authorization.

## Authentication

1. Sign in to obtain a token:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"admin123"}'
```

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresInMs": 86400000,
  "username": "admin",
  "role": "ADMIN"
}
```

2. Send the token on every protected request:

```bash
curl http://localhost:8080/api/equipment \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9..."
```

Self-registration is available at `POST /api/auth/register` and always creates a `TECHNICIAN`
account. Use `GET /api/auth/me` to inspect the current user.

In Swagger UI, click **Authorize** and paste the token (without the `Bearer ` prefix).

## Pagination

List endpoints accept the standard `page`, `size`, and `sort` parameters, for example:

```
GET /api/equipment?page=0&size=20&sort=name,asc&status=OPERATIONAL&search=press
```

They return a stable envelope:

```json
{
  "content": [ ... ],
  "page": 0,
  "size": 20,
  "totalElements": 4,
  "totalPages": 1,
  "first": true,
  "last": true
}
```

Defaults: page size `20`, max page size `100`.

## API reference

All endpoints below require a bearer token unless noted otherwise.

### Auth — `/api/auth`

| Method | Path       | Access | Description                        |
|--------|------------|--------|------------------------------------|
| POST   | `/login`   | Public | Exchange credentials for a JWT     |
| POST   | `/register`| Public | Register a new technician account  |
| GET    | `/me`      | Any    | Current user profile               |

### Equipment — `/api/equipment`

| Method | Path   | Access | Description                                            |
|--------|--------|--------|--------------------------------------------------------|
| GET    | `/`    | Any    | List. Filters: `status`, `search`; paginated           |
| GET    | `/{id}`| Any    | Get one item of equipment                              |
| POST   | `/`    | ADMIN  | Create equipment                                       |
| PUT    | `/{id}`| ADMIN  | Update equipment                                       |
| DELETE | `/{id}`| ADMIN  | Delete equipment                                       |

### Technicians — `/api/technicians`

| Method | Path   | Access | Description                          |
|--------|--------|--------|--------------------------------------|
| GET    | `/`    | Any    | List. Filter: `active`; paginated    |
| GET    | `/{id}`| Any    | Get one technician                   |
| POST   | `/`    | ADMIN  | Create technician                    |
| PUT    | `/{id}`| ADMIN  | Update technician                    |
| DELETE | `/{id}`| ADMIN  | Delete technician                    |

### Maintenance records — `/api/maintenance-records`

| Method | Path   | Access              | Description                                                   |
|--------|--------|---------------------|---------------------------------------------------------------|
| GET    | `/`    | Any                 | List. Filters: `equipmentId`, `technicianId`, `status`; paginated |
| GET    | `/{id}`| Any                 | Get one record                                                |
| POST   | `/`    | ADMIN, TECHNICIAN   | Create a record                                               |
| PUT    | `/{id}`| ADMIN, TECHNICIAN   | Update a record                                               |
| DELETE | `/{id}`| ADMIN               | Delete a record                                               |

### Maintenance schedules — `/api/maintenance-schedules`

| Method | Path   | Access | Description                                                      |
|--------|--------|--------|------------------------------------------------------------------|
| GET    | `/`    | Any    | List. Filters: `active`, `equipmentId`; paginated                |
| GET    | `/due` | Any    | Active schedules due within `withinDays` (default `0` = today)   |
| GET    | `/{id}`| Any    | Get one schedule                                                 |
| POST   | `/`    | ADMIN  | Create a schedule                                                |
| PUT    | `/{id}`| ADMIN  | Update a schedule                                                |
| DELETE | `/{id}`| ADMIN  | Delete a schedule                                                |

### Health check

`GET /api/test` → `Equipment Maintenance Tracker API is working!` (public)

## Example requests

Log in and capture a token (PowerShell):

```powershell
$token = (Invoke-RestMethod -Method Post http://localhost:8080/api/auth/login `
  -ContentType "application/json" `
  -Body '{"username":"admin","password":"admin123"}').token
```

Create equipment:

```bash
curl -X POST http://localhost:8080/api/equipment \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $token" \
  -d '{
    "name": "Hydraulic Press",
    "category": "Press",
    "serialNumber": "HP-1001",
    "manufacturer": "Acme",
    "model": "P-500",
    "location": "Plant A - Bay 3",
    "purchaseDate": "2023-04-12",
    "status": "OPERATIONAL"
  }'
```

Create a maintenance record (admin or technician):

```bash
curl -X POST http://localhost:8080/api/maintenance-records \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $token" \
  -d '{
    "equipmentId": 1,
    "technicianId": 1,
    "type": "PREVENTIVE",
    "status": "SCHEDULED",
    "scheduledDate": "2026-01-15",
    "description": "Quarterly hydraulic fluid change"
  }'
```

Schedules due in the next 30 days:

```bash
curl "http://localhost:8080/api/maintenance-schedules/due?withinDays=30" \
  -H "Authorization: Bearer $token"
```

## Error format

All API errors share one shape. Validation errors add `fieldErrors`:

```json
{
  "timestamp": "2026-12-08T10:15:30Z",
  "status": 401,
  "error": "Unauthorized",
  "message": "Invalid username or password",
  "path": "/api/auth/login",
  "fieldErrors": null
}
```

Status codes: `400` invalid input, `401` missing/invalid credentials, `403` insufficient role,
`404` not found, `409` duplicate/conflict, `500` unexpected error.

## Data model

- **Equipment** — catalog item with serial number, location, status.
- **Technician** — person who performs maintenance, with an active flag.
- **MaintenanceRecord** — a work order linked to equipment and (optionally) a technician.
- **MaintenanceSchedule** — recurring preventive maintenance with a `nextDueDate`.
- **AppUser** — login account with a hashed password and `ADMIN`/`TECHNICIAN` role.

## Project structure

```
src/main/java/com/armand/maintenancetracker
├── config/       Security, CORS, OpenAPI, and demo data seeding
├── controller/   REST controllers
├── dto/          Request/response records with validation
├── entity/       JPA entities (including AppUser)
├── enums/        Status/type/frequency/role enums
├── exception/    Custom exceptions and global error handling
├── mapper/       Entity ↔ DTO mapping
├── repository/   Spring Data JPA repositories
├── security/     JWT service, filter, user details, auth handlers
└── service/      Business logic and transactions

src/main/resources
├── application.properties         Shared config; file-based H2 by default
├── application-mysql.properties   Optional MySQL profile
├── application-test.properties    H2 in-memory config for tests
└── static
    ├── index.html    Single-page UI shell
    ├── styles.css    Responsive styling
    ├── app.js        Auth, routing, tables, filters, modal forms
    └── favicon.svg   Tab icon
```

## Disclaimer

This project was built with AI assistance. It is intended as a portfolio/demo project — review the
code and replace the development defaults (JWT secret, demo accounts, database credentials) before
using it in a real production environment.

## License

MIT — see [LICENSE](LICENSE).
