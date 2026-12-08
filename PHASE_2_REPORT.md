# Phase 2 Implementation & Verification Report — SmartBiz

**Phase:** Phase 2 — Database & Authentication  
**Branch:** `feat/phase-2-auth-database` (branched from Phase 1 commit `5ed775a`; uncommitted awaiting approval)  
**Protected Branches:** `master` (`34598c2`) and `backup/legacy-billing-v1` (`34598c2`) remain untouched  
**Date:** 2026-12-06

---

## 1. Architecture Implemented

Phase 2 establishes the multi-tenant PostgreSQL persistence model, Spring Security + JWT authentication, refresh-token rotation with reuse detection, business-scoped RBAC, and the React authentication & onboarding UI—without implementing Phase 3+ product/inventory CRUD, billing/checkout workflows, or AI features.

### Backend (`com.smartbiz.core`)
- **`domain.model` & `domain.repository`:** All 12 required domain models (`User`, `Business`, `BusinessMembership`, `Role`, `Customer`, `Product`, `Category`, `Invoice`, `InvoiceItem`, `Payment`, `InventoryTransaction`, `Expense`) plus `RefreshToken`, with `BigDecimal` (`NUMERIC(12, 2)`) for all monetary amounts and `businessId`-scoped repository methods.
- **`security`:**
  - `JwtProperties` + `JwtService`: HMAC-SHA256 (`jjwt 0.12.6`) access tokens; fails fast at startup if `JWT_SECRET` is missing or `< 32` bytes.
  - `JwtAuthenticationFilter`: Validates Bearer JWT, verifies active `User`, and re-verifies live active `BusinessMembership` against the database on every request.
  - `TokenHashUtil`: Cryptographically random 256-bit opaque refresh tokens (`SecureRandom`) hashed via `SHA-256` before persistence.
  - `BusinessAccessGuard`: Enforces `business_id` membership and role checks (`OWNER`, `ADMIN`, `STAFF`) on every business-scoped action.
- **`config.SecurityConfig`:**
  - `BCryptPasswordEncoder(12)` password hashing.
  - Stateless `SessionCreationPolicy.STATELESS`.
  - CSRF protection (`CookieCsrfTokenRepository.withHttpOnlyFalse()` / `X-XSRF-TOKEN`) enforced on cookie-backed routes (`/api/v1/auth/refresh`, `/api/v1/auth/logout`).
  - CORS allow-list with `allowCredentials = true` and `X-XSRF-TOKEN` header support.
  - RFC 7807 `ProblemDetail` JSON responses for `401 Unauthorized` and `403 Forbidden`.
- **`auth` & `business`:**
  - `RefreshTokenService`: Single-use rotation, `HttpOnly; SameSite=Strict; Path=/api/v1/auth` cookie delivery, and automatic token-family revocation (`revokeActiveByFamilyId` + `reuseDetectedAt`) when a revoked token is replayed.
  - `AuthService` / `AuthController`: Registration, login, refresh rotation, logout, `/me` profile, and `/switch-business`.
  - `BusinessService` / `BusinessController`: Business onboarding (`POST /api/v1/businesses` assigning `OWNER`), listing caller's businesses, member listing, adding members (`OWNER`/`ADMIN`, with `OWNER` grant restricted to `OWNER`), and role updates (`OWNER` only, sole-owner demotion blocked).

### Frontend (`/frontend/src`)
- **`lib/apiClient.ts`:** Stores JWT access tokens strictly **in memory** (never `localStorage`), attaches `Authorization: Bearer ...` and `X-XSRF-TOKEN`, enables `withCredentials: true`, and performs deduplicated 401 refresh retries.
- **`context/AuthContext.tsx`:** Restores sessions silently via `/api/v1/auth/refresh` on mount and manages `login`, `register`, `logout`, `switchBusiness`, and `onboardBusiness`.
- **`components/auth/ProtectedRoute.tsx` & `GuestRoute.tsx`:** Redirects unauthenticated users to `/login` and onboarded-less users to `/onboarding`.
- **Pages & Layout:** `LoginPage.tsx`, `RegisterPage.tsx`, `OnboardingPage.tsx`, `SettingsPage.tsx` (profile + workspace + member/role management), and updated `Sidebar.tsx`, `Topbar.tsx` (workspace switcher + role badge + logout), and `DashboardPage.tsx`.

---

## 2. Database Schema (`V2__phase2_auth_and_core_schema.sql`)

Flyway migration `backend/src/main/resources/db/migration/V2__phase2_auth_and_core_schema.sql` validates under `spring.jpa.hibernate.ddl-auto=validate` and defines:
- `users` (`id`, `full_name`, `email` unique, `password_hash`, `is_active`, `last_login_at`, timestamps)
- `businesses` (`id`, `name`, `currency_code`, `tax_rate_percent`, `invoice_prefix`, `address`, `phone`, `email`, `is_active`, timestamps)
- `business_memberships` (`id`, `user_id`, `business_id`, `role` in `OWNER|ADMIN|STAFF`, `is_active`, unique `(user_id, business_id)`)
- `refresh_tokens` (`id`, `user_id`, `active_business_id`, `family_id`, `token_hash` unique SHA-256, `replaced_by_token_hash`, `expires_at`, `revoked_at`, `reuse_detected_at`, `created_at`)
- `categories`, `customers`, `products` (with `unit_price`/`cost_price` `NUMERIC(12,2)`, `@Version`), `invoices`, `invoice_items`, `payments`, `inventory_transactions`, `expenses`

---

## 3. Phase 2 API Endpoints

| Method | Endpoint | Access | Purpose |
| --- | --- | --- | --- |
| `GET` | `/api/v1/auth/csrf` | Public | Issues `XSRF-TOKEN` cookie and token for cookie-backed auth actions |
| `POST` | `/api/v1/auth/register` | Public | Registers user (BCrypt hash), optional initial business (`OWNER`), sets refresh cookie |
| `POST` | `/api/v1/auth/login` | Public | Authenticates email/password, issues JWT + `HttpOnly` refresh cookie |
| `POST` | `/api/v1/auth/refresh` | Cookie + CSRF | Rotates refresh token, detects reuse, issues fresh JWT |
| `POST` | `/api/v1/auth/logout` | Cookie + CSRF | Revokes token family and clears refresh cookie (`204`) |
| `GET` | `/api/v1/auth/me` | Authenticated | Returns current user profile, active business, role, and memberships |
| `POST` | `/api/v1/auth/switch-business` | Authenticated | Verifies membership (`403` if non-member) and issues business-scoped JWT |
| `POST` | `/api/v1/businesses` | Authenticated | Creates new business workspace with caller as `OWNER` |
| `GET` | `/api/v1/businesses` | Authenticated | Lists businesses where caller holds an active membership |
| `GET` | `/api/v1/businesses/{businessId}` | Member | Returns business details (`403` if non-member) |
| `GET` | `/api/v1/businesses/{businessId}/members` | Member | Lists active business members (`403` if non-member) |
| `POST` | `/api/v1/businesses/{businessId}/members` | `OWNER`, `ADMIN` | Adds user to business (`ADMIN` cannot assign `OWNER`) |
| `PATCH` | `/api/v1/businesses/{businessId}/members/{membershipId}/role` | `OWNER` | Updates member role; blocks demoting sole `OWNER` |

---

## 4. Environment Variables & Setup Commands

Updated `.env.example` and `docker-compose.yml` to require:
- `JWT_SECRET` — HMAC-SHA256 signing secret (minimum 32 characters; never committed or hardcoded in production config)
- `JWT_ACCESS_EXPIRATION_MS` (default `900000` / 15 min)
- `JWT_REFRESH_EXPIRATION_MS` (default `604800000` / 7 days)
- `JWT_COOKIE_SECURE` (`false` in local HTTP dev, `true` behind HTTPS)

### Setup & Verification Commands
```powershell
# Backend tests (H2 PostgreSQL-mode + Flyway V1 & V2 + Hibernate validate)
cd backend
.\mvnw.cmd -B -o test

# Run backend locally without Docker Desktop (requires JWT_SECRET env var)
$env:JWT_SECRET="replace-with-a-random-32-plus-char-local-secret"
.\mvnw.cmd -B -o spring-boot:run "-Dspring-boot.run.profiles=local"

# Frontend build & Vitest tests
cd ..\frontend
npm run build
npm test

# AI Service regression tests
cd ..\ai-service
python -m pytest -v
```

---

## 5. Verification & Test Results

| Suite / Check | Command | Outcome | Scope Verified |
| --- | --- | --- | --- |
| **Backend JUnit** | `.\mvnw.cmd -B -o test` | **PASSED (`10/10`)** | `AuthAndSecurityIntegrationTest` (BCrypt, SHA-256 refresh storage, login, `/me`, CSRF on refresh/logout, rotation, reuse detection revoking family, logout), `BusinessIsolationAndRbacIntegrationTest` (onboarding, cross-business `403`, `OWNER`/`ADMIN`/`STAFF` RBAC, sole-owner guard), `DomainSchemaRepositoryTest` (all 12 core entities + `BigDecimal` + tenant queries), `HealthControllerTest`, `GlobalExceptionHandlerTest`, `SmartBizApplicationTests`. |
| **Frontend Build** | `npm --prefix frontend run build` | **PASSED** | `tsc -b && vite build` (`dist/` compiled with zero TypeScript errors). |
| **Frontend Vitest** | `npm --prefix frontend test` | **PASSED (`9/9`)** | `AuthFlow.test.tsx` (protected route redirect, login + in-memory token + zero `localStorage`, business switch, logout, onboarding redirect), `AppShell.test.tsx`, `apiClient.test.ts`. |
| **AI Service Pytest** | `python -m pytest -v` | **PASSED (`4/4`)** | Phase 1 health & RFC 7807 error regression suite. |

---

## 6. Known Limitations (PostgreSQL / Docker Environment)

1. **Docker Desktop & PostgreSQL Unavailable Locally:** Port `5432` was unreachable (`TcpTestSucceeded: False`) and the Docker Desktop named pipe (`//./pipe/dockerDesktopLinuxEngine`) was unavailable during Phase 2 execution.
2. **Test / Local Database Engine:** All Flyway (`V1`, `V2`) and JPA `ddl-auto: validate` checks ran against H2 `2.3.232` in `MODE=PostgreSQL` (`application-test.yml` / `application-local.yml`). Production PostgreSQL `application.yml` remains unmodified and strictly enforces PostgreSQL + Flyway + `validate`. Once Docker Desktop is started, run `docker compose --env-file .env up --build` (with `.env` copied from `.env.example`) to run `V1` and `V2` against live PostgreSQL 16.
3. **Spring Security Startup Warning:** `UserDetailsServiceAutoConfiguration` still logs a generated dev password warning because authentication is handled directly via `AuthService` + `JwtAuthenticationFilter` (no form-login `UserDetailsService` is used).
4. **Deferred to Later Phases:** Password-reset email delivery, product/inventory CRUD APIs, billing/invoice checkout APIs, reporting, and AI workflows remain intentionally unimplemented per Phase 2 scope.
