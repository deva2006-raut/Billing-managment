# Development Roadmap — SmartBiz Migration & Implementation Plan

**Project:** SmartBiz – AI-Powered Business Management Platform  
**Legacy Baseline:** `Billing-managment-main` (Audited 2026-12-06)  
**Target Stack:** React + TypeScript + Vite | Java 21 + Spring Boot | PostgreSQL + Flyway + Spring Data JPA | Spring Security + JWT | Python + FastAPI | JUnit + Pytest + Vitest | Docker

---

## 1. Migration Strategy: Strangler-Safe Phased Build

Because the legacy application has **no backend, no automated tests, no build tooling, and critical structural defects** (`index.html` path mismatches, `localStorage` coupling, `djb2` auth), an in-place patch of the vanilla JS files is counterproductive. Instead, SmartBiz will be built cleanly in a structured monorepo layout while **preserving the legacy files intact on a Git backup branch** (`backup/legacy-billing-v1`) until full feature parity and verification are complete.

### Planned Target Monorepo Layout (Executed only after Phase 1 approval)
```text
smartbiz/
├── legacy/                     # Read-only archive or preserved on backup/legacy-billing-v1
├── frontend/                   # React + TypeScript + Vite + Vitest
├── backend/                    # Java 21 + Spring Boot + Flyway + JUnit 5
├── ai-service/                 # Python 3.12 + FastAPI + Pytest
├── docker-compose.yml
└── README.md
```

---

## 2. Implementation Phases & Quality Gates

### Phase 0: Repository Hygiene & Safe Backup (Pre-requisite)
- **Actions:**
  - Initialize Git (if working from ZIP extract) and connect remote without force-pushing or overwriting existing files.
  - Create immutable backup branch `backup/legacy-billing-v1` containing the untouched audited baseline + the 6 architecture/audit documents.
  - Create development branch `feat/smartbiz-foundation`.
- **Exit Gate:** `git status` clean; `backup/legacy-billing-v1` verified.

### Phase 1: Infrastructure, Database Schema & Authentication Foundation
- **Deliverables:**
  - `docker-compose.yml` for PostgreSQL 16 + backend + frontend + ai-service skeletons.
  - Spring Boot 3.x (Java 21) project setup with Flyway `V1__init_core_auth_tables.sql` (`businesses`, `users`, `refresh_tokens`, `password_reset_tokens`, `audit_logs`).
  - Spring Security + JWT authentication (`/auth/register`, `/login`, `/refresh`, `/logout`, `/forgot-password`, `/reset-password`, `/me`), BCrypt hashing, RBAC (`ADMIN`, `MANAGER`, `CASHIER`), RFC 7807 `ProblemDetail` exception handler.
  - React + TypeScript + Vite app shell with Auth context, protected routes, Sidebar/Header layout, Login/Register/Profile pages, and Business Settings (`/api/v1/business`).
- **Testing Gate:**
  - **JUnit 5 + Testcontainers:** Auth registration, login, BCrypt verification, JWT validation, RBAC 403 enforcement, Flyway `V1` validation.
  - **Vitest:** Login/Register form validation and protected route redirect tests.

### Phase 2: Product Catalog & Inventory Ledger
- **Deliverables:**
  - Flyway `V2__init_products_and_inventory.sql` (`products`, `stock_movements`, `customers`).
  - Backend CRUD + search/pagination + atomic stock adjustments + soft-archiving + `@Version` optimistic locking.
  - Frontend `ProductsPage`, `ProductFormModal` (explicitly verifying **edit updates existing product**—fixing `BUG-02`), stock adjustment modal, and Customer directory.
- **Testing Gate:**
  - **JUnit 5:** Product update vs duplicate regression test, negative stock rejection (`409 Conflict`), concurrent stock update test, soft-archive protection.
  - **Vitest:** Product create/edit form tests, XSS payload escaping verification in product table.

### Phase 3: Multi-Item POS Sales, Billing & Invoice PDF Engine
- **Deliverables:**
  - Flyway `V3__init_sales_and_invoices.sql` (`sales`, `sale_items`, `invoices`).
  - Transactional checkout endpoint (`POST /api/v1/sales`) with `Idempotency-Key`, multi-line cart, server-side price/tax/discount calculation, atomic stock deduction, and immutable snapshot creation.
  - Sequential invoice numbering and server-side PDF generator (`GET /api/v1/invoices/{id}/pdf`).
  - Frontend POS/Sales cart builder, Invoices list & detail view, PDF download, and optional one-time Legacy `localStorage` JSON importer.
- **Testing Gate:**
  - **JUnit 5:** Multi-item transactional rollback when 1 item lacks stock; historical invoice immutability after product price edit/archive; PDF endpoint returns valid `%PDF` bytes.
  - **Vitest:** Cart subtotal/tax preview and checkout submission tests.

### Phase 4: Unified Dashboard & Reporting Engine
- **Deliverables:**
  - Backend `/api/v1/dashboard/summary`, `/api/v1/reports/sales`, `/top-products`, `/export` (CSV with formula-injection neutralization).
  - Unifies Dashboard and Reports metrics (resolving `BUG-03`, `BUG-04`, and `BUG-06`).
  - Frontend Dashboard KPI cards, interactive revenue charts, and date-range Reports page.
- **Testing Gate:**
  - **JUnit 5:** Exact parity between Dashboard `totalSalesAmount` and Reports `totalRevenue` across edits/archives/cancellations; ISO date sorting & filtering tests.
  - **Vitest:** Dashboard card rendering and date filter state tests.

### Phase 5: Python + FastAPI AI Microservice
- **Deliverables:**
  - Flyway `V4__init_ai_insights.sql` (`ai_insights`).
  - FastAPI service (`ai-service/`) with internal service-key middleware, Pydantic schemas, and read-only PostgreSQL analytical queries scoped by `business_id`.
  - Features:
    1. **Demand Forecasting** (7/14/30-day SKU predictions with sparse-data fallback).
    2. **Smart Reorder Alerts** (days-until-stockout & recommended order quantity).
    3. **Revenue/Sales Anomaly Detection** (rolling Z-score/IQR spike & drop detection).
    4. **AI Business Assistant** (grounded Q&A endpoint querying verified business metrics).
  - Spring Boot BFF proxy (`/api/v1/ai/*`) + Frontend AI Insights dashboard & Assistant UI.
- **Testing Gate:**
  - **Pytest:** Forecasting accuracy/fallback tests on empty, sparse, and seasonal synthetic datasets; tenant isolation (`business_id` scoping); internal auth rejection (`401`/`403`) without service key.
  - **JUnit 5:** BFF proxy RBAC (`CASHIER` denied, `MANAGER`/`ADMIN` allowed) and downstream timeout/circuit-breaker handling.
  - **Vitest:** AI Insights & Assistant panel rendering and loading/error states.

### Phase 6: Security Hardening, E2E Verification & Docker Production Packaging
- **Deliverables:**
  - Production multi-stage Dockerfiles + Nginx reverse proxy + CSP/security headers.
  - Full E2E smoke test flow (Register -> Add Product -> Multi-item Sale -> Invoice PDF -> Reports -> AI Forecast).
  - Dependency vulnerability scan, secret scan, and deployment documentation.
- **Exit Gate:** All `JUnit`, `Pytest`, and `Vitest` suites green in Dockerized CI environment; zero high/critical security findings.

---

## 3. Risk Register & Mitigations

| Risk | Likelihood | Impact | Mitigation |
| --- | --- | --- | --- |
| **Overwriting or losing legacy source/data** | Medium | High | Snapshot legacy baseline on `backup/legacy-billing-v1` before Phase 1; build optional `localStorage` JSON importer. |
| **Concurrency overselling stock** | Medium | High | Use `@Transactional` + `SELECT ... FOR UPDATE` or optimistic `@Version` retries in PostgreSQL during `POST /api/v1/sales`. |
| **Financial rounding / float drift** | High (if floats used) | High | Strictly use Java `BigDecimal` (`RoundingMode.HALF_UP`) and PostgreSQL `NUMERIC(12,2)`. |
| **Sparse data breaking AI forecasts** | High (new businesses) | Medium | Implement deterministic statistical fallback (simple moving average / minimum-history guard) in FastAPI when <14 days of sales exist. |
| **FastAPI / Spring Boot coupling or downtime** | Medium | Medium | Isolate FastAPI behind Spring Boot BFF with short timeouts and graceful degradation (core billing works even if AI service is restarting). |
| **AI Assistant hallucinating numbers** | Medium | High | Ground all AI responses in explicit SQL/Pandas aggregations scoped by `business_id`; return cited metrics alongside natural language. |
