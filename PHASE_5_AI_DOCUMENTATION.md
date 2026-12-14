# SmartBiz — Phase 5 AI Service Documentation

**Service:** `ai-service` (Python 3.14, FastAPI, Pydantic v2)  
**Internal Endpoints:** `POST /internal/v1/ai/forecast`, `POST /internal/v1/ai/insights`  
**Public Spring Boot Endpoints:** `GET /api/v1/analytics/ai/forecast`, `GET /api/v1/analytics/ai/insights`

---

## 1. Architecture & Data Minimization

- **Zero Direct Database Access:** The Python AI service has no PostgreSQL credentials, ORM connection, or direct database network access.
- **Anonymized Aggregation Only:** Spring Boot (`AiAnalyticsService`) aggregates daily business totals (`metric_date`, `net_revenue`, `gross_sales`, `invoice_count`, `active_expenses`) and SKU demand summaries (`product_ref`, `sku`, `product_name`, `current_stock`, `reorder_level`, `units_sold_in_window`, `window_days`) inside the active business context before invoking `AiServiceClient`.
- **No Customer PII:** Customer names, phone numbers, emails, GSTINs, and addresses are never included in `PyForecastRequest` or `PyInsightsRequest`. Pydantic schemas set `ConfigDict(extra="forbid")` to reject unexpected fields at the boundary.
- **Explicit ISO-8601 Dates:** `AiPayloads` (`DailyMetricPoint`, `ForecastPointDto`, `AnomalyItemDto`) enforces `@JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")` alongside Spring Boot's injected `RestClient.Builder` so dates always serialize as `YYYY-MM-DD` strings rather than JSON arrays.

---

## 2. Authentication & Secret Isolation

- **Service-to-Service Key:** Requests to `/internal/v1/ai/*` require HTTP header `X-Internal-Service-Key` validated via constant-time comparison (`verify_internal_service_key` in `ai-service/app/core/security.py`) against `os.getenv("INTERNAL_SERVICE_KEY")`.
- **Zero Frontend Exposure:** `INTERNAL_SERVICE_KEY` exists solely in backend/AI service environment variables (`application.yml` -> `smartbiz.ai-service.internal-key` and Python `Settings.internal_service_key`). It is never exposed in `VITE_*` variables, frontend bundles, API responses, or logs.
- **RBAC:** Public endpoints `/api/v1/analytics/ai/forecast` and `/api/v1/analytics/ai/insights` require authenticated `OWNER` or `ADMIN` workspace membership (`STAFF` receives `403 Forbidden`).

---

## 3. Forecasting, Demand & Anomaly Methodology

### A. Sales Revenue Forecast (`POST /internal/v1/ai/forecast`)
- **Minimum Data Guard (`MIN_FORECAST_POINTS = 7`):** When fewer than `7` daily points are present, returns `status: "INSUFFICIENT_DATA"` with `predicted_total_revenue: null`, `predictions: []`, and an explicit `insufficient_data_reason` (`"At least 7 daily historical data points are required for revenue forecasting (received N)."`).
- **Model (When `>= 7` points):** Blended estimator combining:
  - Ordinary Least Squares (`_fit_linear_regression`) linear trend over historical daily revenue
  - 7-day linearly weighted moving average (`_weighted_recent_average`)
- **Confidence Intervals:** Computes `CONFIDENCE_Z_90 = 1.645` (`90% interval`) widening over horizon step (`lower_bound >= 0`, `upper_bound >= predicted_revenue`) from residual/sample daily variance.
- **Estimated Orders:** Derived from historical mean order size vs forecasted daily revenue.

### B. SKU Demand & Stockout Risk (`_predict_product_demand`)
- Computes average daily demand (`units_sold_in_window / window_days`) when `window_days >= 7`:
  - `OUT_OF_STOCK`: `current_stock == 0` (`estimated_days_to_stockout = 0.0`)
  - `HIGH`, `MEDIUM`, `LOW`: based on `estimated_days_to_stockout` and `reorder_level`
  - `INSUFFICIENT_DATA`: when historical observation window `< 7` days (`avg_daily_demand = null`, `estimated_days_to_stockout = null`)

### C. Intelligent Insights & Anomaly Detection (`POST /internal/v1/ai/insights`)
- **Trend Comparison:** Compares recent half vs earlier half of `daily_series` when `>= 7` points exist (`UP`, `DOWN`, `FLAT`).
- **Z-Score Anomalies (`MIN_ANOMALY_POINTS = 14`):** Flags daily `REVENUE` and `EXPENSE` outliers where `|z-score| >= 2.0` (`MEDIUM` / `HIGH` severity, `SPIKE` / `DROP` direction) only when `>= 14` days with non-zero variance exist. Otherwise sets `anomaly_detection_ready: false` with an explicit `anomaly_insufficient_reason`.
- **Profit Quality & Low-Stock Insights:** Surfaces warnings when cost snapshot coverage is incomplete (`profit_available = false`) or SKUs are at/below `reorder_level`.

---

## 4. Resilience & Limitations

- **Graceful Degradation:** Explicit connect (`3000ms` default) and read (`8000ms` default) timeouts prevent slow or offline AI workers from blocking POS/analytics endpoints. Timeouts, connection errors, or `4xx`/`5xx` upstream responses return `status: "UNAVAILABLE"`, `aiServiceAvailable: false`, and an explanatory `serviceNotice`.
- **Explicit Statistical Limitations:** Every forecast and insights payload includes a `limitations` array stating that predictions are statistical estimates over historical aggregated data, do not constitute guarantees, assume approximately stationary variance, and do not capture unscheduled promotions, holidays, or external shocks.
