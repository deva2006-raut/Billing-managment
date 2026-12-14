# SmartBiz — Phase 5 API Documentation

All endpoints below are scoped to the authenticated user's active `business_id` resolved server-side from the validated JWT principal and `BusinessAccessGuard`. Frontend clients must **never** supply `business_id` to override tenant context.

Error payloads follow RFC 7807 `application/problem+json` (`GlobalExceptionHandler`).

---

## 1. Analytics Endpoints (`/api/v1/analytics`)

### Shared Query Parameters
- `preset` (optional): `TODAY` | `THIS_WEEK` | `THIS_MONTH` *(default)* | `THIS_YEAR` | `CUSTOM`
- `from`, `to` (optional `YYYY-MM-DD`): required when `preset=CUSTOM`; `from <= to` validated (`400 Bad Request` on invalid format/inverted range)
- `tz` (optional): IANA timezone ID (e.g., `Asia/Kolkata`, `UTC`)

| Method & Path | Role Policy | Description |
|---|---|---|
| `GET /api/v1/analytics/overview` | `OWNER`, `ADMIN` | Revenue, total sales (incl. tax), active expenses, COGS/gross/net profit (`profitAvailable` + `costCoveragePercent`), paid vs pending amounts, cash collected, invoice counts, previous-period growth %, payment status distribution. |
| `GET /api/v1/analytics/sales` | `OWNER`, `ADMIN` | Sales totals, discounts, AOV, paid/partial/unpaid/cancelled counts, category performance breakdown, daily/weekly/monthly breakdowns. |
| `GET /api/v1/analytics/revenue-trends` | `OWNER`, `ADMIN` | Time-series revenue, gross sales, active expenses, gross profit, and net profit (`granularity`: `DAILY` or `MONTHLY`). |
| `GET /api/v1/analytics/top-products` | `OWNER`, `ADMIN` | Paginated (`page`, `size`) top-selling products with units sold, net revenue, tax, gross sales, and item-level profit availability. |
| `GET /api/v1/analytics/profit` | `OWNER`, `ADMIN` | Net revenue, COGS, gross profit/margin, total active expenses, cancelled expense count, net profit/margin, cost snapshot coverage %, and calculation assumptions. |
| `GET /api/v1/analytics/expenses` | `OWNER`, `ADMIN` | Total active expenses, active/cancelled counts, category shares, monthly trends. Excludes `CANCELLED` records from active spend. |
| `GET /api/v1/analytics/gst` | `OWNER`, `ADMIN` | Persisted invoice snapshot taxable amount, CGST, SGST, IGST totals, tax-rate slab summary, and paginated (`page`, `size`) invoice-wise tax register. |
| `GET /api/v1/analytics/inventory` | `OWNER`, `ADMIN`, `STAFF` | Stock counts, low/out-of-stock products, fast/slow movers, period movement totals (`STOCK_IN`, `STOCK_OUT`, `ADJUSTMENT`, returns). Retail & cost valuation fields (`totalCostValuation`, `productsWithCostCount`, `costValuationCoveragePercent`) are nulled out (`null`) for `STAFF`. |
| `GET /api/v1/analytics/customers` | `OWNER`, `ADMIN` | Active customers, repeat vs one-time breakdown, new vs returning counts, identified vs walk-in spend, customer AOV, paginated (`page`, `size`) top customers. |

---

## 2. Binary Report Export Endpoints (`/api/v1/analytics/exports/{reportType}`)

| Method & Path | Query Params | Role Policy | Response |
|---|---|---|---|
| `GET /api/v1/analytics/exports/sales` | `format=pdf\|xlsx`, `preset`, `from`, `to`, `tz` | `OWNER`, `ADMIN` | `%PDF-1.4` (`application/pdf`) or OOXML `.xlsx` (`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`) with `Content-Disposition: attachment` |
| `GET /api/v1/analytics/exports/profit` | `format=pdf\|xlsx`, `preset`, `from`, `to`, `tz` | `OWNER`, `ADMIN` | Matches Profit & Expenses calculations and `profitUnavailable` state |
| `GET /api/v1/analytics/exports/gst` | `format=pdf\|xlsx`, `preset`, `from`, `to`, `tz` | `OWNER`, `ADMIN` | GST summary and invoice tax breakdown |
| `GET /api/v1/analytics/exports/inventory` | `format=pdf\|xlsx`, `preset`, `from`, `to`, `tz` | `OWNER`, `ADMIN`, `STAFF` | Omits cost valuation columns when caller is `STAFF` |
| `GET /api/v1/analytics/exports/expenses` | `format=pdf\|xlsx`, `preset`, `from`, `to`, `tz` | `OWNER`, `ADMIN` | Active expense rows & total active expenses (`CANCELLED` excluded) |
| `GET /api/v1/analytics/exports/customers` | `format=pdf\|xlsx`, `preset`, `from`, `to`, `tz` | `OWNER`, `ADMIN` | Customer spend and order rankings |

Unsupported `reportType` or `format` returns `400 Bad Request`.

---

## 3. Expense Management Endpoints (`/api/v1/expenses`)

| Method & Path | Role Policy | Behavior & Rules |
|---|---|---|
| `GET /api/v1/expenses` | `OWNER`, `ADMIN`, `STAFF` | Paginated (`page`, `size`) filtered by `search`, `category`, `status` (`ACTIVE`\|`CANCELLED`), `from`, `to` (`incurred_on` range). |
| `POST /api/v1/expenses` | `OWNER`, `ADMIN`, `STAFF` | Creates `ACTIVE` expense (`amount > 0`, `category`, `title`, `incurredOn`, optional `notes`). Returns `201 Created`. |
| `GET /api/v1/expenses/{id}` | `OWNER`, `ADMIN`, `STAFF` | Returns single business-scoped expense or `404 Not Found` across tenants. |
| `PUT /api/v1/expenses/{id}` | `OWNER`, `ADMIN` (`STAFF` -> `403`) | Updates active expense fields. Rejects editing `CANCELLED` expenses with `409 Conflict`. |
| `POST /api/v1/expenses/{id}/cancel` | `OWNER`, `ADMIN` (`STAFF` -> `403`) | Soft-cancels active expense with mandatory non-blank `reason`. Persists `status=CANCELLED`, `cancelledAt`, `cancelledByUserId`, `cancellationReason`. Returns `409 Conflict` if already cancelled. |
| `DELETE /api/v1/expenses/{id}` | `OWNER`, `ADMIN` (`STAFF` -> `403`) | Soft-cancels using optional `reason` query parameter (defaults to `Cancelled via delete request`). **Never physically deletes rows.** |

---

## 4. Public AI Intelligence Endpoints (`/api/v1/analytics/ai/*`)

| Method & Path | Query Params | Role Policy | Behavior |
|---|---|---|---|
| `GET /api/v1/analytics/ai/forecast` | `horizonDays` (`14` default), `lookbackDays` (`60` default), `tz` | `OWNER`, `ADMIN` (`STAFF` -> `403`) | Aggregates anonymized daily totals & product demand via Spring Boot, calls Python AI service using `X-Internal-Service-Key`, and returns `aiServiceAvailable`, `status` (`READY` \| `INSUFFICIENT_DATA` \| `UNAVAILABLE`), predictions with 90% confidence bounds, SKU reorder estimates, and limitations. |
| `GET /api/v1/analytics/ai/insights` | `lookbackDays` (`60` default), `tz` | `OWNER`, `ADMIN` (`STAFF` -> `403`) | Returns sales trend direction/percent, anomaly readiness/items (`>= 14` days required), low-stock alerts, structured insights, and limitations. |

---

## 5. Internal Python FastAPI Endpoints (`ai-service`, `/internal/v1/ai/*`)

- **Authentication Header (Required):** `X-Internal-Service-Key` matching environment variable `INTERNAL_SERVICE_KEY`. Missing/invalid header -> `401`/`403`; misconfigured server key -> `503`.
- **Schema Validation:** Strict Pydantic v2 (`extra="forbid"`); extra fields (such as raw customer PII) return `422 Unprocessable Entity`.

| Method & Path | Summary |
|---|---|
| `POST /internal/v1/ai/forecast` | Accepts `ForecastRequest` (`business_ref`, `currency_code`, `forecast_horizon_days`, ISO-date `daily_series`, `products`); returns `ForecastResponse`. |
| `POST /internal/v1/ai/insights` | Accepts `InsightsRequest` (`business_ref`, `currency_code`, ISO-date `daily_series`, `products`, `profit_available`, `cost_coverage_percent`); returns `InsightsResponse`. |
| `GET /health` | Public AI service health check returning `{"status": "UP", ...}`. |
