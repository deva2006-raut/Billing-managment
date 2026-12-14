# API Requirements — SmartBiz Platform

**Base URL (Public Core API):** `/api/v1` (Java 21 + Spring Boot)  
**Base URL (Internal AI API):** `/internal/v1` (Python + FastAPI — reachable only from Spring Boot)  
**Content Type:** `application/json` (except `GET /api/v1/invoices/{id}/pdf` -> `application/pdf`, `GET /api/v1/reports/export` -> `text/csv`)  
**Error Standard:** RFC 7807 `ProblemDetail` (`type`, `title`, `status`, `detail`, `instance`, `errors[]`)

---

## 1. Cross-Cutting API Conventions

1. **Authentication:** `Authorization: Bearer <jwt_access_token>` on all protected routes. Refresh token stored in `HttpOnly; Secure; SameSite=Strict` cookie (or rotated token endpoint).
2. **Tenant Isolation:** `businessId` is extracted exclusively from the verified JWT claims (`sub`, `businessId`, `role`)—never trusted from client request bodies or query parameters.
3. **Pagination & Sorting:** Standard Spring Data query params: `?page=0&size=20&sort=createdAt,desc`.
4. **Validation:** Jakarta Bean Validation (`@NotBlank`, `@Positive`, `@DecimalMin`, `@Size`) on all DTOs; unknown fields rejected or ignored cleanly.
5. **Idempotency:** `POST /api/v1/sales` supports `Idempotency-Key` header to prevent accidental double-billing on retries.

### Role Matrix
- **`ADMIN`:** Full access (business settings, user management, products, sales, invoices, reports, AI).
- **`MANAGER`:** Products, stock adjustments, customers, sales, invoices, reports, AI insights.
- **`CASHIER`:** View products, create sales, view/download invoices, view personal profile.

---

## 2. Authentication & User Management (`/api/v1/auth`, `/api/v1/users`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Public | Registers a new Business + initial `ADMIN` user. Validates password strength, hashes with BCrypt, returns JWT + user profile. |
| `POST` | `/api/v1/auth/login` | Public | Authenticates email + password, records `last_login_at` & real IP in `audit_logs`, issues access + refresh tokens. |
| `POST` | `/api/v1/auth/refresh` | Public (Cookie/Token) | Rotates refresh token and issues new short-lived access JWT. |
| `POST` | `/api/v1/auth/logout` | Authenticated | Revokes active refresh token in `refresh_tokens`. |
| `POST` | `/api/v1/auth/forgot-password` | Public | Generates hashed single-use token in `password_reset_tokens`; triggers real email/notification adapter (always returns `202 Accepted` to avoid email enumeration). |
| `POST` | `/api/v1/auth/reset-password` | Public | Validates reset token + expiry, updates BCrypt password hash, revokes existing refresh tokens. |
| `GET` | `/api/v1/auth/me` | Authenticated | Returns current user (`id`, `fullName`, `email`, `role`, `createdAt`, `businessId`). Never returns `passwordHash`. |
| `GET` | `/api/v1/users` | `ADMIN` | Lists staff accounts in the business. |
| `POST` | `/api/v1/users` | `ADMIN` | Creates `MANAGER` or `CASHIER` account within the business. |
| `PATCH` | `/api/v1/users/{id}/status` | `ADMIN` | Activates or deactivates a staff member. |

---

## 3. Business Settings (`/api/v1/business`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/business` | Authenticated | Returns business name, logo URL, `currencyCode`, `taxRatePercent`, `invoicePrefix`, contact info. |
| `PUT` | `/api/v1/business` | `ADMIN` | Updates business branding and billing configuration (replaces hardcoded `DEVA` and `$`). |

---

## 4. Products & Inventory (`/api/v1/products`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/products` | Authenticated | Paginated list with `?search=`, `?category=`, `?lowStockOnly=true`, `?includeArchived=false`. |
| `GET` | `/api/v1/products/{id}` | Authenticated | Returns full product details + current `stockQuantity`. |
| `POST` | `/api/v1/products` | `ADMIN`, `MANAGER` | Creates product (`sku`, `name`, `category`, `unitPrice`, `costPrice`, `stockQuantity`, `reorderLevel`, `description`) and logs `INITIAL` stock movement. |
| `PUT` | `/api/v1/products/{id}` | `ADMIN`, `MANAGER` | **Updates existing product** cleanly (eliminates legacy duplicate-creation bug). Does not corrupt historical `sale_items`. |
| `POST` | `/api/v1/products/{id}/stock-adjustments` | `ADMIN`, `MANAGER` | Atomic restock or manual adjustment (`delta`, `movementType`, `reason`). Rejects negative resulting balance (`409 Conflict`). |
| `GET` | `/api/v1/products/{id}/stock-movements` | `ADMIN`, `MANAGER` | Paginated inventory audit trail for the product. |
| `DELETE` | `/api/v1/products/{id}` | `ADMIN`, `MANAGER` | Soft-archives product (`isArchived=true`) if referenced by sales, or deletes if never sold—protecting historical integrity. |

---

## 5. Customers (`/api/v1/customers`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/customers` | Authenticated | Paginated customer search (`?search=`). |
| `POST` | `/api/v1/customers` | Authenticated | Creates customer (`name`, `email`, `phone`, `address`). |
| `PUT` | `/api/v1/customers/{id}` | `ADMIN`, `MANAGER` | Updates customer details. |

---

## 6. Sales & Billing (`/api/v1/sales`, `/api/v1/invoices`)

### 6.1 Sales Endpoints
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/sales` | Authenticated | **Atomic checkout:** accepts `customerId` (optional), `paymentMethod`, `discountAmount` (optional), and `items: [{ productId, quantity }]`. Server looks up authoritative `unitPrice`, applies business tax rate, checks/decrements stock with locking, records `sale_items` snapshots, logs `SALE` `stock_movements`, and generates sequential `Invoice`. |
| `GET` | `/api/v1/sales` | Authenticated | Paginated sales history (`?from=`, `?to=`, `?status=`). |
| `GET` | `/api/v1/sales/{id}` | Authenticated | Detailed sale breakdown with line items and linked invoice ID. |
| `POST` | `/api/v1/sales/{id}/cancel` | `ADMIN`, `MANAGER` | Voids a sale, restores stock via `RETURN` `stock_movements`, and marks linked invoice `VOID`. |

**Example `POST /api/v1/sales` Request:**
```json
{
  "customerId": null,
  "paymentMethod": "CARD",
  "discountAmount": 5.00,
  "items": [
    { "productId": "550e8400-e29b-41d4-a716-446655440000", "quantity": 2 },
    { "productId": "7c9e6679-7425-40de-944b-e07fc1f90ae7", "quantity": 1 }
  ]
}
```

### 6.2 Invoice Endpoints
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/invoices` | Authenticated | Paginated list of invoices (`?search=`, `?status=`, `?from=`, `?to=`). |
| `GET` | `/api/v1/invoices/{id}` | Authenticated | Full immutable invoice payload (business snapshot, line items, taxes, totals). |
| `GET` | `/api/v1/invoices/{id}/pdf` | Authenticated | Streams server-rendered PDF (`application/pdf`, `Content-Disposition: attachment; filename="INV-2026-00001.pdf"`). |

---

## 7. Dashboard & Reports (`/api/v1/dashboard`, `/api/v1/reports`)

| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/dashboard/summary` | Authenticated | Returns authoritative KPIs: `totalProducts`, `availableUnits`, `lowStockCount`, `totalSoldUnits`, `currentStockValue` (using remaining stock, fixing legacy `BUG-04`), `totalSalesAmount` (using `sales.total_amount`, fixing legacy `BUG-03`). |
| `GET` | `/api/v1/reports/sales` | `ADMIN`, `MANAGER` | Date-wise aggregated & itemized sales (`?from=`, `?to=`, `?groupBy=day|week|month`) using ISO-8601 dates (fixing legacy locale sorting `BUG-06`). |
| `GET` | `/api/v1/reports/top-products` | `ADMIN`, `MANAGER` | Top products by revenue and units sold over date window. |
| `GET` | `/api/v1/reports/export` | `ADMIN`, `MANAGER` | Exports filtered sales report as CSV (`text/csv`) with formula-injection neutralization (`=`, `+`, `-`, `@` prefix escaping). |

---

## 8. AI Service Endpoints

### 8.1 Public BFF Endpoints (Spring Boot `/api/v1/ai/*`)
| Method | Endpoint | Access | Description |
| --- | --- | --- | --- |
| `GET` | `/api/v1/ai/forecast/demand` | `ADMIN`, `MANAGER` | Proxies to FastAPI for 7/14/30-day SKU demand forecast (`?horizonDays=14&productId=...`). |
| `GET` | `/api/v1/ai/inventory/reorder` | `ADMIN`, `MANAGER` | Returns prioritized reorder alerts (`daysUntilStockout`, `recommendedOrderQty`, `urgency`). |
| `GET` | `/api/v1/ai/insights/anomalies` | `ADMIN`, `MANAGER` | Returns statistical revenue/volume anomalies for the past 30–90 days. |
| `POST` | `/api/v1/ai/assistant/query` | `ADMIN`, `MANAGER` | Accepts `{ "question": "..." }` and returns grounded natural-language insights + supporting metrics. |

### 8.2 Internal FastAPI Endpoints (`/internal/v1/*`)
All require header `X-Internal-Service-Key` validated by FastAPI dependency middleware:
- `GET /internal/v1/health` -> service liveness/DB readiness.
- `POST /internal/v1/forecast/demand` -> `{ businessId, horizonDays, productId? }`
- `POST /internal/v1/inventory/reorder` -> `{ businessId }`
- `POST /internal/v1/insights/anomalies` -> `{ businessId, lookbackDays }`
- `POST /internal/v1/assistant/query` -> `{ businessId, question }`
