# Equipment Maintenance Tracker

[![CI](https://github.com/bit-wizard-411/equipment-maintenance-tracker/actions/workflows/ci.yml/badge.svg)](https://github.com/bit-wizard-411/equipment-maintenance-tracker/actions/workflows/ci.yml)

A full-stack demo for tracking equipment, technicians, maintenance work orders, and recurring
preventive-maintenance schedules. The backend is a Spring Boot REST API with JWT authentication
and role-based access control; the frontend is a dependency-free HTML/CSS/JavaScript single-page
app served by the same Spring Boot process.

It also includes a **local AI Maintenance Copilot**: retrieval-augmented answers grounded in
maintenance manuals with citations, live tracker context, and draft work orders that a human must
confirm. All inference runs on your machine through [Ollama](https://ollama.com) — no API keys,
no cloud calls, no data leaving the host.

## Tech stack

- Java 21
- Spring Boot 4.2 (Web MVC, Data JPA, Bean Validation, Security)
- JWT authentication (JJWT 0.12)
- File-based H2 database by default (no external database needed), MySQL 8 optional
- springdoc-openapi / Swagger UI
- Spring AI 2.1 + Ollama (local chat and embedding models, in-memory vector store)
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
- **Local AI copilot**
  - RAG over bundled synthetic SOPs plus admin-uploaded PDF/Markdown/text manuals
  - Answers cite the manual and page/section used
  - Questions can include live tracker data (status, due schedules, recent work orders)
  - Drafts work orders as a review card; nothing is saved until the user confirms
  - Audit log of AI questions, drafts, models, citations, and latency
  - Degrades gracefully with a clear `503` when Ollama or the model is unavailable

## Screenshots

Dashboard with due-soon schedules and recent work orders:

![Dashboard](docs/screenshots/dashboard.jpg)

Work orders with filters and role-aware actions:

![Work orders](docs/screenshots/work-orders.jpg)

Maintenance Copilot answering from a bundled SOP with an inline citation and live latency:

![Maintenance Copilot](docs/screenshots/copilot.jpg)

## Prerequisites

- JDK 21+
- No database setup required — the app uses a file-based H2 database at `./data/maintenance_tracker`
- Optional: [Ollama](https://ollama.com/download) for the AI copilot (the app runs without it)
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
| `APP_AI_ENABLED`          | `true`                                               | Enable the local AI copilot              |
| `OLLAMA_BASE_URL`         | `http://localhost:11434`                             | Local Ollama server                      |
| `AI_CHAT_MODEL`           | `gemma3:4b`                                          | Ollama chat model                        |
| `AI_EMBEDDING_MODEL`      | `nomic-embed-text`                                   | Ollama embedding model                   |
| `AI_TOP_K`                | `2`                                                  | Manual excerpts retrieved per question   |
| `AI_MAX_CONTEXT_CHARS`    | `2600`                                               | Cap on manual excerpt characters         |
| `AI_SIMILARITY_THRESHOLD` | `0.70`                                               | Minimum similarity for an excerpt        |
| `AI_VECTOR_STORE_PATH`    | `./data/vector-store.json`                           | Persisted embeddings                     |
| `AI_KEEP_ALIVE`           | `30m`                                                | How long Ollama keeps the model loaded   |
| `AI_MAX_UPLOAD_BYTES`     | `10485760` (10 MB)                                   | Maximum manual upload size               |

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

## Local AI Maintenance Copilot

The copilot answers maintenance questions from indexed manuals and can draft work orders.
It is intentionally **retrieval-first and human-in-the-loop**: the model only sees the manual
excerpts and tracker snapshot supplied in the prompt, must cite its sources, and can only
*suggest* a work order — the user reviews and confirms it before anything is written.

### How it works

```
Question ──► embedding (nomic-embed-text) ──► similarity search (top-k)
                                                    │
Tracker data ───────────────────────────────────────┤
                                                    ▼
                                    prompt with labeled excerpts
                                                    │
                                                    ▼
                             local chat model (gemma3:4b via Ollama)
                                                    │
                    ┌───────────────────────────────┴─────────────────┐
                    ▼                                                 ▼
        answer + citations                                JSON draft work order
                    │                                                 │
                    ▼                                                 ▼
             audit log (H2)                              review card in the UI
                                                                      │
                                                       user confirms ─┴─► POST /api/maintenance-records
```

- **Manuals.** Five synthetic SOPs ship in `src/main/resources/ai/manuals/*.md` and are indexed
  lazily on startup (background thread) or first use. Admins can upload PDF, Markdown, or text
  manuals; files are split at section headings and then into overlapping chunks, embedded locally,
  and stored in `./data/vector-store.json` with provenance rows in `manual_documents`.
- **Retrieval.** Embeddings come from `nomic-embed-text` (768 dimensions) and are searched with
  Spring AI's `SimpleVectorStore`. Only the top few excerpts are sent to the chat model, and
  matches below the similarity threshold are dropped so an unrelated SOP is never used as context.
- **Grounding.** Each excerpt is labeled with its SOP ID and page. The system prompt requires
  inline citations such as `[SOP-PUMP-05, page 1]` and tells the model to say when the answer is
  not in the manuals instead of guessing. As a final guard, the server strips any citation whose
  source or page does not match an excerpt that was actually retrieved.
- **Live data.** Tracker questions get a compact snapshot: equipment counts and statuses, schedules
  due within 14 days (including overdue), recent work orders, and the selected equipment if the
  user picked one. Pure procedure questions skip the snapshot so the model cannot attach an
  unrelated asset or work order to a manual answer.
- **Draft work orders.** The model returns structured JSON (`equipmentName`, `type`,
  `scheduledDate`, `description`, `source`). The server validates and normalizes it, resolves the
  equipment, and returns a draft. Creating the record is a separate, explicit user action through
  the normal endpoint.
- **Audit.** Every ask and draft is recorded with the user, action, model, question, answer,
  citation labels, and latency. Admins can read the log from the copilot's **Audit** tab.
- **Failure handling.** If the copilot is disabled or Ollama is unreachable, AI endpoints return
  `503` with a clear message. The rest of the tracker continues to work, and the test suite never
  calls a model (`app.ai.enabled=false` in the test profile).

### Setup

1. Install Ollama from <https://ollama.com/download> and start it.
2. Pull the two models:

   ```bash
   ollama pull gemma3:4b
   ollama pull nomic-embed-text
   ```

3. Run the app normally. Open the **Copilot** button in the header, or check the status:

   ```bash
   curl http://localhost:8080/api/ai/status -H "Authorization: Bearer $token"
   ```

The first startup after a clean `data` folder builds the manual index in the background. On a
4-core CPU this takes roughly 10–30 seconds; the app is usable meanwhile. To disable AI entirely,
set `APP_AI_ENABLED=false` — no Ollama connection is attempted at startup.

### Performance on this machine

Measured on an Intel i5-8250U (4 cores / 8 threads, CPU-only), `gemma3:4b` Q4, `nomic-embed-text`:

| Operation                               | Warm latency      |
|-----------------------------------------|-------------------|
| Embedding one query                     | ~0.2 s            |
| Grounded answer (short question)        | ~30–80 s          |
| Draft work order (JSON)                 | ~25–70 s          |
| First request after cold model load     | add ~30–35 s      |

Prompt processing is the bottleneck at ~21 tokens/s, which is why the prompt is deliberately
small. A GPU or a smaller model will be much faster. Answers are non-streamed; the UI shows a
typing indicator while the local model works.

### AI API

| Method | Path                    | Access            | Description                                      |
|--------|-------------------------|-------------------|--------------------------------------------------|
| GET    | `/api/ai/status`        | Any authenticated | Copilot enabled/available, models, manual count  |
| POST   | `/api/ai/ask`           | ADMIN, TECHNICIAN | Ask a question; returns answer + citations       |
| POST   | `/api/ai/draft-work-order` | ADMIN, TECHNICIAN | Draft a work order; nothing is saved          |
| GET    | `/api/ai/manuals`       | Any authenticated | List indexed manuals                             |
| POST   | `/api/ai/manuals`       | ADMIN             | Upload and index a PDF/Markdown/text manual      |
| GET    | `/api/ai/audit`         | ADMIN             | Paginated AI audit log                           |

Example:

```bash
curl -X POST http://localhost:8080/api/ai/ask \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $token" \
  -d '{"question":"A centrifugal pump is vibrating and suction pressure is low. What should I check first?","equipmentId":null}'
```

```json
{
  "answer": "Check for cavitation first. Inspect the suction strainer and suction pressure [SOP-PUMP-05, page 1]...",
  "citations": [
    {"source": "SOP-PUMP-05", "page": 1, "snippet": "...", "score": 0.764}
  ],
  "model": "gemma3:4b",
  "latencyMs": 52310
}
```

### Evaluation

`docs/ai-eval.md` contains a small evaluation set with expected sources and grading notes.
The short version on `gemma3:4b`: citation labels are reliable when the answer is grounded;
the model occasionally adds generic safety advice, but it refuses unanswerable questions instead
of inventing specifications. `qwen2.5:3b-instruct` produces cleaner JSON but weaker citations
and was kept as an alternate, not the default.

### Safety and limitations

- Answers are **advisory**. Always follow site lockout/tagout, PPE, and OEM procedures.
- The bundled manuals are **synthetic training content** written for this demo, not manufacturer
  documentation. Do not use them for real equipment.
- The copilot cannot execute tools, change equipment state, or create work orders autonomously.
- The vector store is a single shared collection; there are no per-user document permissions yet.
- Local models can be wrong or incomplete. Citations let you verify every claim against the source.

### Tests

```bash
./mvnw test
```

Tests run against an in-memory H2 database using the `test` profile, so no database setup is
needed. The suite covers the domain flow plus authentication, role-based authorization, and the
AI endpoints' disabled-mode behavior. CI does not require Ollama and never calls a model.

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
`404` not found, `409` duplicate/conflict, `500` unexpected error, `503` AI copilot or local model
unavailable.

## Data model

- **Equipment** — catalog item with serial number, location, status.
- **Technician** — person who performs maintenance, with an active flag.
- **MaintenanceRecord** — a work order linked to equipment and (optionally) a technician.
- **MaintenanceSchedule** — recurring preventive maintenance with a `nextDueDate`.
- **AppUser** — login account with a hashed password and `ADMIN`/`TECHNICIAN` role.
- **ManualDocument** — provenance for an indexed manual (title, filename, chunk count, uploader).
- **AiAuditLog** — one row per AI ask/draft with model, citations, and latency.

## Project structure

```
src/main/java/com/armand/maintenancetracker
├── config/       Security, CORS, OpenAPI, AI, and demo data seeding
├── controller/   REST controllers (including AiController)
├── dto/          Request/response records with validation
├── entity/       JPA entities (AppUser, ManualDocument, AiAuditLog, ...)
├── enums/        Status/type/frequency/role/AI-action enums
├── exception/    Custom exceptions and global error handling
├── mapper/       Entity ↔ DTO mapping
├── repository/   Spring Data JPA repositories
├── security/     JWT service, filter, user details, auth handlers
└── service/      Business logic, copilot, knowledge base, audit, context

src/main/resources
├── application.properties         Shared config; file-based H2 by default
├── application-mysql.properties   Optional MySQL profile
├── application-test.properties    H2 in-memory config; AI disabled
├── ai/manuals/                    Bundled synthetic SOPs (Markdown)
└── static
    ├── index.html    Single-page UI shell + copilot drawer
    ├── styles.css    Responsive styling
    ├── app.js        Auth, routing, tables, filters, modal forms, copilot
    └── favicon.svg   Tab icon

docs
├── ai-eval.md                    Copilot evaluation questions and results
└── screenshots/                  Portfolio screenshots
```

## Disclaimer

This project was built with AI assistance. It is intended as a portfolio/demo project — review the
code and replace the development defaults (JWT secret, demo accounts, database credentials) before
using it in a real production environment.

The AI copilot is a local demo, not a certified maintenance system. Its answers are advisory, the
bundled manuals are synthetic, and a qualified person must review every suggestion before acting
on it. No data is sent to a cloud provider; all inference happens through Ollama on your machine.

## License

MIT — see [LICENSE](LICENSE).
