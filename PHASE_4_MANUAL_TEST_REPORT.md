# SmartBiz Phase 4 Manual & Automated Test Report

**Test Date:** 2026-12-13  
**Branch:** `feat/phase-4-pos-billing`  
**Environment:** Windows 11, Java 26.0.1 (compiling `--release 21`), Spring Boot 3.4.5 (`local` H2 `MODE=PostgreSQL` profile for live E2E; `test` H2 profile for JUnit), Node/Vite (`http://127.0.0.1:5173`), Python 3.14.7 / FastAPI (`http://127.0.0.1:8000`).  
**Account Type:** Disposable test accounts only (`Phase4 Tester` / `p4tester_<timestamp>@example.com`).

---

## 1. Automated Verification Results

### Frontend Production Build & Vitest (`frontend/`)
- **Build (`npm --prefix frontend run build`):** `tsc -b && vite build` passed cleanly (`0` TypeScript/Vite errors).
- **Vitest (`npm --prefix frontend test`):** `5` files passed, `17/17` tests passed:
  - `src/test/apiClient.test.ts` (`4` tests)
  - `src/test/AppShell.test.tsx` (`3` tests)
  - `src/test/AuthFlow.test.tsx` (`3` tests)
  - `src/test/Phase3Pages.test.tsx` (`4` tests)
  - `src/test/Phase4Pages.test.tsx` (`3` tests: Customers CRUD + GSTIN validation + deactivation; POS cart calculation + stock guard + checkout completion; Invoice detail + payment recording + Payments ledger)

### Backend JUnit Integration Suite (`backend/`)
- **Command:** `.\mvnw.cmd -B -o test`
- **Result:** `Tests run: 22, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS` in `31.334 s`):
  - `AuthAndSecurityIntegrationTest` (`9` tests)
  - `CategoryIntegrationTest` (`2` tests)
  - `ProductIntegrationTest` (`2` tests)
  - `InventoryIntegrationTest` (`3` tests)
  - `CustomerIntegrationTest` (`2` tests: CRUD, email/GSTIN validation, conflict `409`, purchase history, `STAFF` `403` on delete, cross-business isolation `404`)
  - `PosAndInvoiceIntegrationTest` (`3` tests: multi-item exclusive+inclusive GST calculation, CGST/SGST vs IGST, immutable snapshots after price/tax updates, idempotency deduplication, partial & final payments, overpayment `400`, `%PDF-1.4` verification, insufficient-stock rollback, `DRAFT` -> `issue`, `STAFF` `403` on discounts & cancellation, invoice cancellation stock restoration, and 6-thread concurrent sequential numbering)
  - `SmartBizApplicationTests` (`1` test)

### AI Service Pytest (`ai-service/`)
- **Command:** `C:\Python314\python.exe -m pytest -v`
- **Result:** `4 passed in 0.65s`

---

## 2. Live Browser E2E Verification (`http://127.0.0.1:5173`)

| Step | Flow Tested | Observed Result |
|---|---|---|
| 1 | Register disposable user (`/register`) & onboard `"Phase4 GST Store"` (`/onboarding`) | `POST /api/v1/auth/register` `201`; Dashboard loaded showing `API Online` and `Phase4 GST Store (OWNER)` |
| 2 | Create customer `"Acme Tech"` with GSTIN `27AABCU9603R1ZM` and state `MH` (`/customers`) | Auto-assigned `CUST-0001`, displayed `Active` badge |
| 3 | Create product `"Mechanical Keyboard"` (SKU `KB-P4-01`, `$100.00`, 18% GST exclusive, opening stock `10`) (`/products`) | Listed with SKU `KB-P4-01`, `$100.00`, stock `10` |
| 4 | POS checkout for 2× Keyboard to Acme Tech with Partial Pay `$100.00` via `UPI` (`/sales`) | Estimated Subtotal `$200.00`, GST `$36.00`, Total `$236.00`; created `INV-00001` (`PARTIALLY_PAID`, Paid `$100.00`, Balance `$136.00`) |
| 5 | Inspect `INV-00001`, record remaining `$136.00` via `CASH`, and download PDF (`/invoices`) | CGST `$18.00` + SGST `$18.00` verified; status updated to `PAID` (`$0.00` balance); `GET /pdf` returned `200 OK` (`application/pdf`, `2650` bytes) |
| 6 | Inspect Payments Ledger (`/payments`) | Both `$100.00` (`UPI`) and `$136.00` (`CASH`) records rendered |
| 7 | Inspect Inventory & Stock Ledger (`/inventory`) | Stock updated to `8 PCS` (`Healthy`), `STOCK_OUT` (`-2`, `10 → 8`, `Stock deducted for invoice INV-00001`) logged |

- **Console & Backend Logs:** `0` browser console errors, `0` unexpected `4xx`/`5xx` API responses, and `0` Spring Boot errors/exceptions.

---

## 3. PostgreSQL Verification Status

- Live PostgreSQL 16 container verification remains pending because Docker Desktop engine (`//./pipe/docker_engine`) was not running locally.
