# Phase 1 Troubleshooting Report — SmartBiz

**Date:** 2026-12-06  
**Branch:** `feat/phase-1-foundation` (uncommitted working changes awaiting approval; `backup/legacy-billing-v1` and `master` untouched at `34598c2`)  
**Reported Symptom:** Frontend at `http://127.0.0.1:5173/` displayed `Spring Boot Core API: Offline` with error message `Request failed with status code 500`.

---

## 1. Root Cause Analysis

Inspection of the frontend API client, Vite proxy configuration, Spring Boot `application.yml`, and live Spring Boot startup logs revealed **two linked causes**:

1. **Why Spring Boot was not running on port `8080` (PostgreSQL startup dependency):**
   - `backend/src/main/resources/application.yml` sets `spring.datasource.url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${POSTGRES_DB:smartbiz}`, `spring.flyway.enabled: true`, and `spring.jpa.hibernate.ddl-auto: validate`.
   - Running `.\mvnw.cmd -B spring-boot:run` directly without PostgreSQL failed during startup with:
     ```text
     Caused by: org.flywaydb.core.internal.exception.FlywaySqlException:
     Unable to obtain connection from database: Connection to localhost:5432 refused.
     Caused by: org.postgresql.util.PSQLException: Connection to localhost:5432 refused.
     ```
   - Docker Desktop engine (`npipe:////./pipe/dockerDesktopLinuxEngine`) was not running on Windows, and no local PostgreSQL instance was listening on port `5432`.

2. **Why the frontend showed HTTP `500` instead of a clean unreachable/unavailable error:**
   - `frontend/src/lib/apiClient.ts` targets `VITE_API_BASE_URL || '/api/v1'`.
   - `frontend/vite.config.ts` proxied `/api` to `http://localhost:8080` with no `error` handler on the Vite HTTP proxy.
   - When port `8080` was closed (`ECONNREFUSED`), Vite's `http-proxy` returned **HTTP `500 Internal Server Error`** with an empty body, which `normalizeAxiosError()` surfaced as `"Request failed with status code 500"`.

3. **Health Endpoint Assessment (`HealthService.java`):**
   - `GET /api/v1/health` (`HealthService.checkHealth()`) **does not** throw HTTP `500` when the database query fails—it catches exceptions and returns HTTP `200` with `status: "DEGRADED"` and `database: "DOWN"`.
   - However, Spring Boot's **startup** (`FlywayMigrationInitializer` + `HikariPool` + `EntityManagerFactory`) strictly requires an active database connection, and `HealthService` injected `JdbcTemplate` directly rather than `ObjectProvider<JdbcTemplate>`.

---

## 2. Fixes Implemented (Without Weakening Security or Hiding Errors)

1. **Accurate Proxy Error Handling (`frontend/vite.config.ts`, `frontend/src/lib/apiClient.ts`):**
   - Updated Vite proxy target from `http://localhost:8080` to `http://127.0.0.1:8080` (avoiding IPv6 `::1` vs IPv4 `127.0.0.1` resolution mismatch on Windows).
   - Added a Vite proxy `error` handler returning **HTTP `503 Service Unavailable`** with RFC 7807 JSON (`title: "Backend Unavailable"`, `detail: "Spring Boot backend (127.0.0.1:8080) is not running or unreachable."`) instead of an opaque HTTP `500`.
   - Updated `normalizeAxiosError()` to map non-JSON `502`/`503`/`504` gateway errors to `Backend Unavailable` while keeping genuine `500` backend errors transparent.

2. **Explicit Opt-In Local Profile & Resilient Health Wiring (`backend/`):**
   - **Default/dev/prod behavior preserved:** `backend/src/main/resources/application.yml` remains strictly configured for PostgreSQL + Flyway + `ddl-auto: validate` so genuine PostgreSQL connection errors are never masked in Docker or production.
   - Added `backend/src/main/resources/application-local.yml` (activated **only** when `--spring.profiles.active=local` or `SPRING_PROFILES_ACTIVE=local` is passed) using H2 in `MODE=PostgreSQL` with Flyway `V1__init_foundation.sql` and `ddl-auto: validate` still enforced.
   - Updated `backend/pom.xml` (`h2` scope `test` -> `runtime`) to support the explicit `local` profile.
   - Updated `HealthService.java` to inject `ObjectProvider<JdbcTemplate>` cleanly (returning `NOT_CONFIGURED` if no `JdbcTemplate` bean exists, `DOWN` -> `DEGRADED` if DB probe fails, `UP` when healthy).

3. **Security Unchanged:**
   - `SecurityConfig.java` still permits only `/api/v1/health` and `/actuator/health` and rejects protected routes (e.g., `/api/v1/products`) with HTTP `401 Unauthorized` `ProblemDetail`.

---

## 3. Files Changed

- `frontend/vite.config.ts`
- `frontend/src/lib/apiClient.ts`
- `frontend/src/test/apiClient.test.ts`
- `backend/pom.xml`
- `backend/src/main/java/com/smartbiz/core/health/HealthService.java`
- `backend/src/main/resources/application-local.yml` *(new)*
- `backend/src/test/java/com/smartbiz/core/common/GlobalExceptionHandlerTest.java`
- `PHASE_1_TROUBLESHOOTING_REPORT.md` *(new)*

> **Untouched:** All legacy billing files (`index.html`, `style.css`, `app.js`, `auth.js`, `products.js`, `sales.js`, `bills.js`, `reports.js`), `backup/legacy-billing-v1`, and `master` remain untouched.

---

## 4. Docker Desktop & PostgreSQL Startup Commands (Windows PowerShell)

PostgreSQL is required for the default (`dev`/Docker) backend profile. To run the full PostgreSQL-backed stack on Windows:

```powershell
# 1. Start Docker Desktop on Windows
Start-Process "C:\Program Files\Docker\Docker\Docker Desktop.exe"

# 2. Wait until Docker engine is ready
docker info --format "{{.ServerVersion}}"

# 3. Create .env from template (set POSTGRES_PASSWORD and INTERNAL_SERVICE_KEY)
Copy-Item .env.example .env

# 4. Start PostgreSQL (or the entire SmartBiz stack)
docker compose --env-file .env up -d postgres
# Or full stack:
docker compose --env-file .env up --build
```

To run the backend locally **without Docker/PostgreSQL** for Phase 1 UI/API verification:
```powershell
cd backend
.\mvnw.cmd -B spring-boot:run "-Dspring-boot.run.profiles=local"
```

---

## 5. Commands Executed & Verification Results

| Check | Command | Result |
| --- | --- | --- |
| **Spring Boot without PostgreSQL (Diagnosis)** | `.\mvnw.cmd -B spring-boot:run` | **Reproduced failure:** Exit `1`, `PSQLException: Connection to localhost:5432 refused` (`FlywaySqlException`). |
| **Frontend Build** | `npm --prefix frontend run build` | **PASSED** (`tsc -b && vite build`, `dist/` generated in `3.92s`). |
| **Frontend Tests** | `npm --prefix frontend test` | **PASSED** (`2` test files, `6/6` Vitest tests passed, including new `503` proxy test). |
| **Backend Tests** | `cd backend && .\mvnw.cmd -B -o test` | **PASSED** (`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`). |
| **Live Backend (`local` profile)** | `.\mvnw.cmd -B -o spring-boot:run "-Dspring-boot.run.profiles=local"` | **PASSED** (`Tomcat started on port 8080`, `Started SmartBizApplication in 4.112s`). |
| **Direct Health Endpoint** | `GET http://127.0.0.1:8080/api/v1/health` | **HTTP 200:** `{"status":"UP","service":"smartbiz-backend","version":"0.1.0","database":"UP","timestamp":"2026-12-06T11:42:23.451445500Z"}` |
| **Frontend Vite Proxy Health** | `GET http://127.0.0.1:5173/api/v1/health` | **HTTP 200:** `{"status":"UP","service":"smartbiz-backend","version":"0.1.0","database":"UP","timestamp":"2026-12-06T11:42:23.474766400Z"}` |
| **Protected Route Security Check** | `GET http://127.0.0.1:8080/api/v1/products` | **HTTP 401:** `{"title":"Unauthorized","status":401,"detail":"Authentication is required to access this resource."}` |
| **AI Service Health** | `GET http://127.0.0.1:8000/health` | **HTTP 200:** `{"status":"UP","service":"smartbiz-ai-service","version":"0.1.0","environment":"development"}` |
