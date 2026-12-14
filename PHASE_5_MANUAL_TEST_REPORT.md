# SmartBiz — Phase 5 Manual & Automated Test Report

**Branch:** `feat/phase-5-analytics-ai`  
**Base Commit:** `8749aaf`  
**Local Database Profile:** H2 `MODE=PostgreSQL` with Flyway migrations `V1`–`V5` (`ddl-auto: validate`)  
**PostgreSQL 16 Live Verification:** **PENDING** (`docker info` exited with code `1` — `open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file specified`).

---

## 1. Automated Verification Results

### A. Frontend Build & Vitest (`frontend/`)
- **Build Command:** `npm --prefix frontend run build` (`tsc -b && vite build`)
  - **Result:** **PASSED** (`1708` modules transformed, `dist/assets/index-BdejPfTq.js` 469.22 kB, built in `5.47s`).
- **Test Command:** `npm --prefix frontend test` (`vitest run`)
  - **Result:** **PASSED (`6/6` test files, `21/21` tests, `0` failures, `0` skipped)**:
    - `src/test/apiClient.test.ts` (4 tests)
    - `src/test/AppShell.test.tsx` (Phase 1 shell & health tests)
    - `src/test/AuthFlow.test.tsx` (3 Phase 2 auth/onboarding/logout tests)
    - `src/test/Phase3Pages.test.tsx` (Phase 3 product/category/inventory tests)
    - `src/test/Phase4Pages.test.tsx` (3 Phase 4 customer/POS/invoice tests)
    - `src/test/Phase5Pages.test.tsx` (Dashboard KPIs, unavailable profit & date filters; Reports 5 tabs, retry & PDF/XLSX exports; Expense create/edit/soft-cancel/cancelled-edit block & `STAFF` RBAC; AI Insights `INSUFFICIENT_DATA`, `UNAVAILABLE`, `READY` forecast + SKU demand & `STAFF` RBAC)

### B. Backend Maven JUnit (`backend/`)
- **Command:** `.\mvnw.cmd -B -o test`
- **Result:** **PASSED (`30/30` tests, `0` failures, `0` errors, `0` skipped)** across 14 test classes including:
  - Phase 1–4 regression tests (`SmartBizApplicationTests`, `GlobalExceptionHandlerTest`, Auth/Business, Category, Product, Inventory concurrency, POS checkout/invoice/payment/cancellation suites)
  - `ExpenseIntegrationTest`: CRUD, filter/pagination, mandatory cancellation reason, cancelled-expense `409` immutability, `STAFF` `403` isolation, cross-business `404` isolation
  - `AnalyticsAndExportsIntegrationTest`: Revenue/sales exclusion of `DRAFT`/`CANCELLED`/`VOID`, payment totals without double-counting, incomplete cost snapshot handling (`profitAvailable = false`), active-only expenses, timezone date presets, GST slab/invoice accuracy, inventory cost/movement/STAFF masking, customer repeat/spending metrics, valid `%PDF-1.4` and OOXML `.xlsx` binary outputs for `sales`, `profit`, `gst`, `inventory`, `expenses`, and `customers`, cross-business isolation
  - `AiIntegrationTest`: `X-Internal-Service-Key` forwarding, ISO-8601 `metric_date` string assertion, zero customer PII leakage, `STAFF` `403`, cross-business isolation, offline/timeout/`403` `UNAVAILABLE` degradation

### C. Python AI Service Pytest (`ai-service/`)
- **Command:** `C:\Python314\python.exe -m pytest -v`
- **Result:** **PASSED (`8/8` tests, `0` failures, `0` skipped)**:
  - `tests/test_ai_endpoints.py` (4 tests): `X-Internal-Service-Key` missing/invalid/valid enforcement, `< 7` days `INSUFFICIENT_DATA` guard, `>= 7` days OLS/WMA forecast bounds & product demand prediction, `>= 14` days z-score anomaly detection & `extra="forbid"` PII rejection
  - `tests/test_health.py` (4 tests): `/health`, `/internal/health`, 404, RFC 7807 error formatting

---

## 2. Live Browser E2E Verification (`http://127.0.0.1:5173`)

Executed live against running Vite (`5173`), Spring Boot (`8080`, `local` profile), and FastAPI AI (`8000`) using disposable test accounts only.

| # | Scenario | Result | Observed Evidence |
|---|---|---|---|
| 1 | Login / Auth & Onboarding | **PASS** | Registered `Phase5 E2E` (`phase5.e2e@smartbiz.test`, HTTP `201`), onboarded `Phase5 Commerce` (`USD`, `10%`), redirected to `/` with `API Online`. Logout and re-login (`TestPass123!`, HTTP `200`) succeeded cleanly. |
| 2 | Dashboard Loading | **PASS** | After seeding Category `Electronics`, Product `Smart Monitor` (`SM-100`, cost `$200`, selling `$300`, stock `10`, tax `18%`), Customer `Acme Retail`, and POS Checkout (`INV-00001`, qty `2`, `CASH`), `/` rendered `Total Sales $708.00`, `Net Revenue $600.00`, `GST $108.00`, `Net Profit $200.00`, `Invoices 1`, `Total Customers 1`. |
| 3 | Dashboard Date Filters | **PASS** | Switched `Today`, `This Week`, `This Year`, `Custom` (`2026-12-10` to `2026-12-14`), and `This Month` (`2026-12-01` to `2026-12-14`) without errors. |
| 4 | Reports Navigation | **PASS** | Navigated via sidebar to `/reports`; all 5 tabs (`Sales Analytics`, `Profit & Expenses`, `GST Reports`, `Inventory Analytics`, `Customer Analytics`) rendered. |
| 5 | Sales Report | **PASS** | Displayed `Total Sales $708.00`, `Net Taxable Revenue $600.00`, `Average Order Value $708.00`, category `Electronics` (`2 units`, `$600.00`), top product `Smart Monitor` (`2`, `$600.00`, gross profit `$200.00`). |
| 6 | Expense Creation | **PASS** | Created `Office Fiber` (`Utilities`, `$120.00`, `ACTIVE`, HTTP `201`) and `Cloud Hosting` (`Infrastructure`, `$80.00`, `ACTIVE`, HTTP `201`). |
| 7 | Expense Editing | **PASS** | Edited `Office Fiber` amount `120` -> `150` (HTTP `200`); updated row showed `$150.00`. |
| 8 | Expense Soft Cancellation | **PASS** | Soft-cancelled `Office Fiber` (`Duplicate vendor entry`); status changed to `CANCELLED`, reason shown, `Edit`/`Cancel` buttons removed. `Profit & Expenses` tab correctly excluded `$150.00` cancelled row and computed `Active Expenses $80.00`, `Net Profit $120.00` (`Margin: 20%`). |
| 9 | GST Report | **PASS** | Displayed `Taxable Value $600.00`, `CGST $54.00`, `SGST $54.00`, `IGST $0.00`, `Total GST Collected $108.00`, `18%` slab row, and `INV-00001` (`INTRA_STATE`). |
| 10 | Inventory Report | **PASS** | Displayed `Retail Stock Valuation $2,400.00` (`8` units), `Cost Stock Valuation $1,600.00` (`100%` coverage), `+10 In / -2 Out`, and fast-mover `Smart Monitor`. |
| 11 | Customer Report | **PASS** | Displayed `Active Customers 1`, `0 Repeat • 1 One-Time`, `Identified Customer Spend $708.00`, and `Acme Retail` (`1` order, `$708.00`, `$0.00` outstanding). |
| 12 | PDF Exports | **PASS** | `Sales PDF` downloaded `smartbiz-sales-report.pdf` (`1.7 kB`); `GST PDF` returned HTTP `200` (`application/pdf`, `1649` bytes). |
| 13 | XLSX Exports | **PASS** | `Sales Excel (.xlsx)` and `GST Excel (.xlsx)` returned HTTP `200` (`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`, `2508` bytes for GST). |
| 14 | AI Insights Live Integration | **PASS (after fix)** | First pass uncovered a Spring `RestClient` `LocalDate` array serialization bug (`[2026, 12, 14]`) causing FastAPI `422`. Fixed in `AiServiceClient` + `@JsonFormat` on `AiPayloads`, added `isTextual()` assertion to `AiIntegrationTest`, restarted services, and re-verified `/ai-insights` on `phase5.ai.verify@smartbiz.test`: both `/api/v1/analytics/ai/forecast` and `/api/v1/analytics/ai/insights` returned HTTP `200` (`aiServiceAvailable: true`, `INSUFFICIENT_DATA` `1/7` days, SKU `AIW-1` stock `3`, limitations displayed). |
| 15 | Empty / Unavailable States | **PASS** | Pre-seed empty Dashboard/Categories/Expenses states, `INSUFFICIENT_DATA` (`0/7` and `1/7` days, `0/14` and `1/14` anomaly guard), and graceful `UNAVAILABLE` UI fallback (observed before `LocalDate` fix) all rendered cleanly. |
| 16 | Browser Console Errors | **PASS** | `0` console errors across both E2E verification sessions; `0` failed authenticated XHR/fetch requests. |

---

## 3. Infrastructure Limitations

- Live **PostgreSQL 16** execution remains **PENDING** until Docker Desktop / PostgreSQL 16 is started and `backend` / `docker-compose.yml` are verified against a live PostgreSQL instance.
