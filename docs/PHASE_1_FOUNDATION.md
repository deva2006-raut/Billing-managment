# SmartBiz Documentation Index & Phase 1 Foundation Notes

## Architecture & Audit Reference Documents (Repository Root)
1. `../PROJECT_AUDIT.md` — Audit of the legacy Billing Management application (`backup/legacy-billing-v1`).
2. `../SYSTEM_ARCHITECTURE.md` — Target SmartBiz system architecture.
3. `../DATABASE_DESIGN.md` — PostgreSQL schema & Flyway migration strategy.
4. `../API_REQUIREMENTS.md` — REST & internal AI service contracts.
5. `../LEGACY_FEATURE_MAPPING.md` — Feature parity & bug-resolution traceability.
6. `../DEVELOPMENT_ROADMAP.md` — Phased delivery roadmap.

## Phase 1 Foundation Scope
Phase 1 establishes the multi-service development foundation without modifying the legacy application files:
- **`/frontend`**: React + TypeScript + Vite + Tailwind CSS + React Router + Axios SaaS shell with live backend health check.
- **`/backend`**: Java 21 + Spring Boot (Web, JPA, Security, PostgreSQL, Flyway, Validation) with `/api/v1/health`, RFC 7807 error handling, and request correlation logging.
- **`/ai-service`**: Python + FastAPI + Pydantic service with `/health` and `/internal/v1/health`, structured logging, and standardized JSON error responses.
- **`/docker` & `docker-compose.yml`**: Containerized PostgreSQL 16, backend, ai-service, and Nginx frontend.
