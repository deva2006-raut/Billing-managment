# Phase 2 Manual End-to-End Authentication Verification Report

**Project:** SmartBiz – AI-Powered Business Management Platform  
**Branch:** `feat/phase-2-auth-database` (uncommitted, awaiting approval)  
**Target URLs Verified:** `http://127.0.0.1:5173/` (React + Vite) & `http://127.0.0.1:8080/` (Spring Boot `local` H2 profile)  
**Date:** 2026-12-06  
**Test Accounts:** Disposable `@example.com` test accounts only (no raw passwords or tokens exposed)

---

## 1. End-to-End Browser Test Results

| # | Test Scenario | Expected Outcome | Observed Outcome | Status |
| --- | --- | --- | --- | --- |
| 1 | Unauthenticated access to `/` and `/settings` | Redirect to `/login` | Redirected to `http://127.0.0.1:5173/login` (`Sign in to SmartBiz`) | **PASS** |
| 2 | New user registration without Business Name (`/register`) | User created (`201`), routed to `/onboarding` | `POST /api/v1/auth/register` -> `201`; navigated to `/onboarding` (`Business Onboarding`) | **PASS** |
| 3 | Business onboarding (`/onboarding`) | Creates business with `OWNER` role, lands on `/` | `POST /api/v1/businesses` -> `201`; Dashboard showed `Active Workspace: E2E Test Store (OWNER)`, `API Online`, `Connected`, `smartbiz-backend`, `Database: UP` | **PASS** |
| 4 | Authenticated Dashboard & Settings Profile (`/settings`) | Displays current user, tenant & `OWNER` membership | Confirmed user email, `E2E Test Store` (`USD`, `E2E`, `10%`), and `1 members` (`OWNER`) | **PASS** |
| 5 | Logout & Refresh Token Revocation | Revokes token (`204`), clears cookie, blocks protected pages | `POST /api/v1/auth/logout` -> `204`; subsequent `/`, `/settings` redirected to `/login` with `POST /api/v1/auth/refresh` -> `401` | **PASS** |
| 6 | Duplicate email registration | Rejected with `409 Conflict` & alert | `POST /api/v1/auth/register` -> `409`; UI showed `"An account with this email already exists."` | **PASS** |
| 7 | Login with incorrect password | Rejected with `401 Unauthorized` & alert | `POST /api/v1/auth/login` -> `401`; UI showed `"Invalid email or password."` | **PASS** |
| 8 | Login with valid credentials & Page Reload | Logs in (`200`), persists across reload via `HttpOnly` cookie | `POST /api/v1/auth/login` -> `200`; reload restored session on `/` via `POST /api/v1/auth/refresh` -> `200` | **PASS** |
| 9 | Browser Console & Backend Logs | Zero uncaught JS/React errors or server `500`s | Zero browser console errors; zero Spring Boot `500`/unhandled exceptions | **PASS** |

---

## 2. Reproducible Bug Found During Log Inspection & Minimal Fix Applied

### Bug Observed
While inspecting the Spring Boot `LoggingFilter` output during the initial browser test run, page loads and reloads under React 18 `<StrictMode>` (Vite development mode) emitted **two concurrent `POST /api/v1/auth/refresh` requests at the exact same millisecond** (`18:03:36.346`) with the same single-use refresh cookie:
- `AuthProvider`'s mount `useEffect` called `refreshAuthSession()` directly instead of sharing a module-level in-flight promise lock, causing `<StrictMode>`'s double-mount to fire two simultaneous rotation requests.
- `RefreshTokenRepository.findByTokenHash(...)` read the row without a pessimistic lock, meaning under PostgreSQL concurrency or slight timing skew the second StrictMode call would trigger false-positive refresh-token reuse detection and log the user out on reload.

### Minimal Phase 2 Fix Implemented
1. **`frontend/src/services/authService.ts`:** Added a module-level `inFlightRefresh` deduplication lock inside `refreshAuthSession()` so concurrent calls (including React `<StrictMode>` double-mounts) share a single network `POST /api/v1/auth/refresh` request.
2. **`backend/src/main/java/com/smartbiz/core/domain/repository/RefreshTokenRepository.java` & `RefreshTokenService.java`:** Added `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`findByTokenHashForUpdate`) during `rotateToken(...)` so concurrent refresh attempts serialize cleanly at the database row level.
3. **`frontend/src/test/apiClient.test.ts`:** Added `deduplicates concurrent refreshAuthSession calls (StrictMode safe)`.

### Post-Fix Verification
- **Backend JUnit (`.\mvnw.cmd -B -o test`):** `10/10` tests passed.
- **Frontend Build & Vitest (`npm run build && npm test`):** Build succeeded; `3` test files, `10/10` tests passed.
- **Post-Fix Browser & Backend Log Check:** Reloading `/` after registration/login produced **exactly one** `POST /api/v1/auth/refresh status=200 durationMs=37` in backend logs (`18:08:12.816`), followed by clean logout (`POST /api/v1/auth/logout status=204`) and protected-route redirect (`/settings` -> `/login`).

---

## 3. Captured Host Screenshot Evidence

- Authenticated Platform Dashboard (captured before logout in Pass 1):  
  `C:/Users/Devanshu/.gemini/antigravity/brain/ccace806-d3ab-4e73-ad7f-d486ea6dcb05/browser_evidence/32b798ea-250c-4485-8746-35489a921997/final_step_20.png`
- Post-fix Clean Logged-Out `/login` Redirect State (captured after `/settings` redirect in Pass 2):  
  `C:/Users/Devanshu/.gemini/antigravity/brain/ccace806-d3ab-4e73-ad7f-d486ea6dcb05/browser_evidence/32b798ea-250c-4485-8746-35489a921997/final_step_30.png`

---

## 4. Remaining PostgreSQL Verification Limitations

- **Docker Desktop / PostgreSQL 16 Not Running Locally:** Port `5432` was unreachable and Docker Desktop engine (`//./pipe/dockerDesktopLinuxEngine`) was not running during manual verification.
- **Database Tested:** Manual E2E verification executed against the opt-in `local` Spring Boot profile (H2 `2.3.232` in `MODE=PostgreSQL` with Flyway `V1` and `V2` and `hibernate.ddl-auto=validate`).
- **Remaining Check Before Production:** Once Docker Desktop is started, run `docker compose --env-file .env up --build` (with `.env` copied from `.env.example`) to confirm `V1`, `V2`, `PESSIMISTIC_WRITE` row locking, and the full login/refresh/onboarding flow against live PostgreSQL 16.
