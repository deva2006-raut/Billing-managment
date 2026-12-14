# System Architecture — SmartBiz AI-Powered Business Management Platform

**Version:** 1.0 (Pre-Phase 1 Blueprint)  
**Target Stack:** React + TypeScript + Vite | Java 21 + Spring Boot | PostgreSQL + Spring Data JPA + Flyway | Spring Security + JWT | Python + FastAPI | JUnit + Pytest + Vitest | Docker

---

## 1. Architectural Vision & Design Principles

SmartBiz evolves the legacy client-only Billing Management app into a secure, multi-user, production-grade **modular monolith + specialized AI microservice** platform.

### Core Principles
1. **Single Source of Truth:** All business state, inventory counts, financial calculations, and immutable invoice snapshots live in PostgreSQL, enforced by Spring Boot transactions.
2. **Polyglot Separation of Concerns:**
   - **Java 21 + Spring Boot** owns transactional integrity, authentication/RBAC, inventory locking, billing, reporting, and API orchestration.
   - **Python + FastAPI** owns statistical forecasting, anomaly detection, reorder optimization, and LLM/AI business assistant workflows.
   - **React + TypeScript + Vite** owns responsive UI/UX, client state caching, form validation, and role-aware views.
3. **Security by Default:** Zero trust in client calculations; JWT authentication, BCrypt password hashing, RBAC, parameterized JPA queries, and React auto-escaping eliminate legacy XSS and auth-bypass flaws.
4. **Reproducible Environments:** Every service is containerized via Docker and orchestrated through Docker Compose with Flyway managing all database schema evolution.

---

## 2. High-Level Architecture Diagram

```mermaid
flowchart LR
    User["Business User (Admin / Manager / Cashier)"] -->|"HTTPS / Browser"| FE["Frontend SPA (React + TypeScript + Vite + Nginx)"]
    FE -->|"REST JSON + JWT Bearer (/api/v1/*)"| BE["Core Backend (Java 21 + Spring Boot 3)"]
    BE -->|"Spring Data JPA / JDBC + Flyway"| DB[("PostgreSQL 16")]
    BE -->|"Internal HTTP + Service Token (/internal/v1/*)"| AI["AI Service (Python 3.12 + FastAPI)"]
    AI -->|"Read-Only Analytical Queries"| DB
```

### Why Backend-for-Frontend (BFF) Routing for AI?
The React frontend communicates **only** with the Spring Boot API (`/api/v1/ai/*`). Spring Boot validates the user's JWT, verifies tenant/role permissions, enriches/scopes the request with `businessId`, and proxies the call to FastAPI using a shared internal service token (`X-Internal-Service-Key` or internal mTLS/JWT). This prevents exposing the AI service directly to the public internet and centralizes auth, rate limiting, and audit logging.

---

## 3. Component Breakdown

### 3.1 Frontend Layer (`frontend/`)
- **Stack:** React 18+, TypeScript (strict mode), Vite, React Router, TanStack Query (or equivalent server-state manager), Tailwind CSS or CSS Modules, Vitest + React Testing Library.
- **Responsibilities:**
  - Authentication flows (Login, Register, Forgot/Reset Password, JWT access-token memory storage + refresh flow).
  - Role-based navigation & route guards (`ADMIN`, `MANAGER`, `CASHIER`).
  - **Modules:**
    - `Dashboard`: Live KPI cards, revenue trend chart, AI low-stock & anomaly banners.
    - `Products & Inventory`: Searchable/paginated catalog, Add/Edit modal/page (fixing legacy duplicate bug), stock adjustment drawer, low-stock badges.
    - `POS / Sales`: Multi-item cart builder, live subtotal/tax/discount calculation (previewed locally, finalized authoritatively by Spring Boot), customer selector.
    - `Invoices / Bills`: Filterable invoice list, detail view, server-generated or verified PDF download.
    - `Reports`: Date-range revenue reports, top-selling products, CSV/PDF export.
    - `AI Insights`: Demand forecast charts, smart reorder suggestions, interactive AI Business Assistant chat panel.
    - `Settings / Profile`: Business branding (name, logo, currency, tax rate) replacing hardcoded `DEVA` and `$`, plus user management for Admins.

### 3.2 Core Backend Service (`backend/`)
- **Stack:** Java 21 (LTS), Spring Boot 3.x, Spring Web, Spring Security, Spring Data JPA (Hibernate), Flyway, Bean Validation (`jakarta.validation`), OpenPDF/iText (or PDFBox) for invoice PDF generation, SpringDoc OpenAPI, JUnit 5 + Mockito + Testcontainers.
- **Layered Package Structure (`com.smartbiz.core`):**
  - `config/`: Security filter chain, JWT provider, CORS, OpenAPI, WebClient/RestClient for FastAPI.
  - `auth/`: Authentication controllers, user registration/login, refresh token rotation, password reset tokens.
  - `business/`: Business profile & configuration (currency, tax %, invoice prefix, branding).
  - `product/`: Product CRUD, SKU lookup, inventory stock ledger (`StockMovement`), optimistic/pessimistic concurrency control.
  - `customer/`: Customer directory for B2B/B2C billing.
  - `sale/`: Transactional multi-item checkout (`@Transactional`), atomic stock decrement, historical price snapshot in `sale_items`.
  - `invoice/`: Sequential invoice numbering (`INV-YYYY-00001`), immutable invoice generation, PDF streaming endpoint.
  - `report/`: Aggregation queries (daily/monthly revenue, category/product performance, stock valuation using current remaining units).
  - `ai/`: BFF proxy & orchestration service communicating with FastAPI and persisting generated insights.
  - `common/`: Global `@RestControllerAdvice` returning RFC 7807 `ProblemDetail`, audit entity base class, pagination helpers.

### 3.3 AI Microservice (`ai-service/`)
- **Stack:** Python 3.12+, FastAPI, Uvicorn, Pydantic v2, SQLAlchemy (read-only session for historical series) / `psycopg`, `pandas`/`numpy`/`scikit-learn` or `statsmodels` for time-series forecasting, optional LLM adapter (configured via env vars, never hardcoded), Pytest + `httpx`.
- **Responsibilities:**
  1. **Demand Forecasting (`/internal/v1/forecast/demand`):** Predicts 7/14/30-day unit demand per product using historical `sale_items` time series (with graceful fallback to moving average / exponential smoothing for sparse datasets).
  2. **Reorder Recommendations (`/internal/v1/inventory/reorder`):** Combines current `stock_quantity`, `reorder_level`, and forecasted velocity to calculate days-until-stockout and suggested reorder quantity.
  3. **Sales & Revenue Anomaly Detection (`/internal/v1/insights/anomalies`):** Flags statistical spikes/drops (e.g., Z-score / IQR over rolling window) in daily revenue or SKU velocity.
  4. **AI Business Assistant (`/internal/v1/assistant/query`):** Translates natural-language questions (e.g., *"Which products are likely to stock out this week?"*) into safe, read-only structured queries/summaries scoped strictly to `business_id`.

### 3.4 Database Layer (`PostgreSQL` + `Flyway`)
- **Stack:** PostgreSQL 16, HikariCP connection pooling, Flyway SQL migrations (`src/main/resources/db/migration/V{N}__{description}.sql`).
- **Key Guarantees:**
  - `hibernate.ddl-auto=validate` in production/staging—Flyway is the sole owner of schema changes.
  - `NUMERIC(12,2)` for all monetary fields (eliminating JavaScript IEEE-754 floating-point drift).
  - Immutable price/name snapshots on `sale_items` and `invoices`.

---

## 4. Key Request Flows

### 4.1 Transactional Sale & Invoice Generation Flow

```mermaid
sequenceDiagram
    actor U as Cashier / User
    participant FE as React SPA
    participant BE as Spring Boot API
    participant DB as PostgreSQL

    U->>FE: Select products, quantities, customer & click Complete Sale
    FE->>BE: POST /api/v1/sales (JWT + Idempotency-Key + items[])
    BE->>BE: Validate JWT, Role & DTOs
    BE->>DB: BEGIN TRANSACTION
    BE->>DB: SELECT products ... FOR UPDATE (or version check)
    alt Insufficient stock
        BE-->>DB: ROLLBACK
        BE-->>FE: 409 Conflict (ProblemDetail: insufficient stock)
    else Stock sufficient
        BE->>DB: Decrement products.stock_quantity & INSERT stock_movements
        BE->>DB: INSERT sales & sale_items (snapshot unit_price, product_name)
        BE->>DB: INSERT invoices (sequential invoice_number)
        BE->>DB: COMMIT
        BE-->>FE: 201 Created (Sale + Invoice summary)
    end
    U->>FE: Click Download PDF
    FE->>BE: GET /api/v1/invoices/{id}/pdf (JWT)
    BE->>DB: Fetch immutable invoice & sale_items
    BE-->>FE: 200 OK (application/pdf stream)
```

### 4.2 AI Insights & Forecasting Flow

```mermaid
sequenceDiagram
    actor U as Manager / Admin
    participant FE as React SPA
    participant BE as Spring Boot BFF
    participant AI as FastAPI AI Service
    participant DB as PostgreSQL

    U->>FE: Open AI Insights / Dashboard
    FE->>BE: GET /api/v1/ai/reorder-recommendations (JWT)
    BE->>BE: Extract businessId & verify MANAGER/ADMIN role
    BE->>AI: POST /internal/v1/inventory/reorder (X-Internal-Service-Key, businessId)
    AI->>DB: Read historical sale_items & current products (scoped by businessId)
    AI->>AI: Compute sales velocity, days-to-stockout & confidence
    AI-->>BE: 200 OK (Structured recommendations JSON)
    BE-->>FE: 200 OK (Recommendations)
```

---

## 5. Security Architecture

| Concern | Legacy Implementation | SmartBiz Target Architecture |
| --- | --- | --- |
| Password Storage | Unsalted `djb2` in `localStorage` | BCrypt (cost 12) or Argon2id in PostgreSQL |
| Session & Auth | `localStorage['currentUser']` trusted blindly | Stateless JWT access tokens (short-lived, e.g. 15m) + rotated HttpOnly/secure refresh tokens |
| Authorization | None (all logged-in users identical) | Spring Security `@PreAuthorize` RBAC (`ADMIN`, `MANAGER`, `CASHIER`) + `business_id` tenant scoping |
| XSS Protection | Raw `innerHTML` & inline `onclick` | React JSX auto-escaping + strict Content-Security-Policy (CSP) headers |
| SQL Injection | N/A (`localStorage`) | Parameterized Spring Data JPA / SQLAlchemy bound parameters only |
| Service-to-Service | N/A | Internal service API key / HMAC or internal JWT between Spring Boot and FastAPI; FastAPI not exposed publicly |
| Secrets | None (`.env` in `.gitignore`) | Externalized via Docker environment variables / secret mounts; never committed |

---

## 6. Testing & Deployment Architecture

### 6.1 Testing Pyramid
- **Backend (`JUnit 5`):** Unit tests for pricing/tax/stock domain logic; `@WebMvcTest` for controller security & validation; `@DataJpaTest` / `@SpringBootTest` with PostgreSQL Testcontainers for Flyway migrations and concurrent checkout locking.
- **AI Service (`Pytest`):** Unit tests for forecasting/anomaly algorithms (including sparse/empty data edge cases); FastAPI `TestClient` contract tests with mocked or test PostgreSQL data.
- **Frontend (`Vitest` + React Testing Library):** Component rendering, form validation (including edit mode vs create mode), cart total previews, auth guard redirects, and mocked API integration tests.

### 6.2 Docker Deployment Topology
A single `docker-compose.yml` orchestrates 4 isolated containers on an internal bridge network (`smartbiz-net`):
1. `postgres` (`postgres:16-alpine` + named volume `smartbiz_pgdata` + healthcheck)
2. `backend` (multi-stage Eclipse Temurin JDK 21 build -> JRE 21 Alpine runtime, depends on `postgres` healthy)
3. `ai-service` (Python 3.12 slim + Uvicorn, depends on `postgres` healthy, exposed only on internal Docker network)
4. `frontend` (multi-stage Node build with Vite -> Nginx Alpine serving static assets + reverse-proxying `/api/` to `backend:8080`)
