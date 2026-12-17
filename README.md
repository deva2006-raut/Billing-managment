# SmartBiz — AI-Powered Business Management Platform

SmartBiz is a full-stack evolution of the legacy Billing Management System into a modular, secure, AI-enabled SaaS platform.

> **Legacy Preservation Notice:** The original static Billing Management application (`index.html`, `style.css`, `app.js`, `auth.js`, `products.js`, `sales.js`, `bills.js`, `reports.js`) is preserved untouched on branch `backup/legacy-billing-v1` (baseline commit `34598c2`) and remains unmodified at the repository root during the Phase 1 foundation build.

---

## Architecture Overview (Phase 1 Foundation)

| Layer | Directory | Stack |
| --- | --- | --- |
| Frontend SPA | `/frontend` | React 18, TypeScript, Vite, Tailwind CSS, React Router, Axios, Vitest |
| Core Backend | `/backend` | Java 21 (target), Spring Boot 3.4.5, Spring Web, Data JPA, Security, Validation, Flyway, PostgreSQL, JUnit 5 |
| AI Service | `/ai-service` | Python, FastAPI, Pydantic, Uvicorn, Pytest |
| Infrastructure | `/docker` & root | Docker, Docker Compose, PostgreSQL 16, Nginx, `.env.example` |
| Documentation | `/docs` & root `*.md` | Audit, architecture, DB design, API contracts, legacy mapping, roadmap |

---

## Project Structure

```text
├── frontend/               # React + TypeScript + Vite SaaS dashboard shell
├── backend/                # Java 21 + Spring Boot API + Flyway migrations
├── ai-service/             # Python + FastAPI AI microservice foundation
├── docker/                 # Service Dockerfiles and Nginx reverse-proxy config
├── docs/                   # Phase documentation index
├── docker-compose.yml      # Multi-service orchestration (PostgreSQL, backend, ai-service, frontend)
├── .env.example            # Environment variable template (copy to .env)
└── *.md                    # Audit & target architecture specifications
```

---

## Setup & Running Locally

### 1. Environment Configuration
Copy `.env.example` to `.env` and replace all `CHANGE_ME_*` placeholders before starting services:

```bash
cp .env.example .env
```

### 2. Run via Docker Compose (Full Stack)
Ensure Docker Desktop / Docker Engine is running:

```bash
docker compose --env-file .env up --build
```

- Frontend: `http://localhost:5173`
- Backend Health: `http://localhost:8080/api/v1/health`
- AI Service Health: `http://localhost:8000/health`

### 3. Run Services Individually (Development)

#### Frontend (`/frontend`)
```bash
cd frontend
npm install
npm run dev       # Starts Vite dev server on http://localhost:5173 (proxies /api -> localhost:8080)
npm run build     # Type-checks and builds production bundle
npm test          # Runs Vitest suite
```

#### Backend (`/backend`)
Requires PostgreSQL running (configured via `.env` / environment variables) for `dev`/`prod` runtime, or runs standalone in `local` (H2) / `test` profiles:
```bash
cd backend
./mvnw test                 # Windows: .\mvnw.cmd test
./mvnw spring-boot:run      # Windows: .\mvnw.cmd spring-boot:run
```

**Production HTTPS Requirements (`SPRING_PROFILES_ACTIVE=prod`):**
- Activate the `prod` profile (`SPRING_PROFILES_ACTIVE=prod`); [`application-prod.yml`](backend/src/main/resources/application-prod.yml) unconditionally enforces `Secure=true` on both `smartbiz_refresh_token` and `XSRF-TOKEN` cookies and enables `server.forward-headers-strategy=framework`.
- Terminate TLS at your reverse proxy / load balancer (such as Nginx or an HTTPS ingress) and forward `X-Forwarded-Proto: https` and `Host`.
- Configure production secrets and origin allow-lists via environment variables: `POSTGRES_PASSWORD`, `JWT_SECRET` (minimum 32 characters), `INTERNAL_SERVICE_KEY`, and HTTPS `CORS_ALLOWED_ORIGINS`.

#### AI Service (`/ai-service`)
```bash
cd ai-service
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
pytest -v
```

---

## Documentation Index

- `docs/PRODUCTION_OPERATIONS_RUNBOOK.md` — Authoritative as-built operations guide: architecture, environment variable names, Flyway setup, deployment, roles, backup/restore test plan, troubleshooting
- `PROJECT_AUDIT.md` — Audit of the legacy Billing Management codebase
- `SYSTEM_ARCHITECTURE.md` — Target SmartBiz system architecture (design history)
- `DATABASE_DESIGN.md` — PostgreSQL relational schema & Flyway plan (design history; see runbook and `backend/src/main/resources/db/migration` for the as-built schema)
- `API_REQUIREMENTS.md` — Early REST & internal AI API contracts (design history; see Phase 3–5 docs and runbook for as-built endpoints and roles)
- `LEGACY_FEATURE_MAPPING.md` — Legacy-to-SmartBiz traceability matrix
- `DEVELOPMENT_ROADMAP.md` — Phased delivery roadmap
- `PHASE_1_REPORT.md` — Phase 1 implementation and verification report
- `PHASE_1_TROUBLESHOOTING_REPORT.md` — Phase 1 troubleshooting notes
- `PHASE_2_REPORT.md`, `PHASE_3_REPORT.md`, `PHASE_4_REPORT.md`, `PHASE_5_REPORT.md` — Phase implementation reports
- `PHASE_3_API_DOCUMENTATION.md`, `PHASE_4_API_DOCUMENTATION.md`, `PHASE_5_API_DOCUMENTATION.md` — As-built API references
- `PHASE_5_AI_DOCUMENTATION.md` — AI service architecture, authentication and limitations
- `docs/RLS_REMEDIATION_PROPOSED.sql` — Proposed (not executed) RLS/grants remediation; requires explicit approval
- `docs/PHASE_1_FOUNDATION.md` — Phase 1 foundation notes

---

## License

MIT © 2026 Devanshu Raut
