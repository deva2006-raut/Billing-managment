# Database Design — SmartBiz Platform

**Database Engine:** PostgreSQL 16  
**ORM:** Spring Data JPA (Hibernate)  
**Migration Tool:** Flyway (`classpath:db/migration`)

---

## 1. Design Goals & Legacy Schema Resolution

In the legacy system, data resides in five flat `localStorage` keys (`users`, `currentUser`, `products`, `sales`, `bills`) with no foreign keys, no multi-tenant isolation, floating-point currency math, and mutable references that break historical reports when a product is edited or deleted.

SmartBiz resolves these flaws using:
- **Normalized Relational Schema** with explicit foreign keys and `ON DELETE RESTRICT` on historical sales/invoices.
- **Multi-Business Scoping (`business_id`)** so every user, product, customer, sale, and invoice belongs cleanly to a business workspace.
- **Exact Decimal Arithmetic (`NUMERIC(12, 2)`)** for all prices, taxes, discounts, and totals.
- **Inventory Ledger (`stock_movements`)** separating current stock balance from historical sales events.
- **Immutable Sale & Invoice Snapshots** preserving `product_name`, `sku`, and `unit_price` at time of sale.
- **Flyway Versioned Migrations** with `spring.jpa.hibernate.ddl-auto=validate`.

---

## 2. Entity-Relationship Diagram

```mermaid
erDiagram
    BUSINESSES ||--o{ USERS : employs
    BUSINESSES ||--o{ PRODUCTS : owns
    BUSINESSES ||--o{ CUSTOMERS : serves
    BUSINESSES ||--o{ SALES : records
    BUSINESSES ||--o{ INVOICES : issues
    BUSINESSES ||--o{ AI_INSIGHTS : generates

    USERS ||--o{ REFRESH_TOKENS : holds
    USERS ||--o{ PASSWORD_RESET_TOKENS : requests
    USERS ||--o{ SALES : processes
    USERS ||--o{ STOCK_MOVEMENTS : performs
    USERS ||--o{ AUDIT_LOGS : triggers

    PRODUCTS ||--o{ STOCK_MOVEMENTS : tracks
    PRODUCTS ||--o{ SALE_ITEMS : referenced_in
    PRODUCTS ||--o{ AI_INSIGHTS : analyzed_for

    CUSTOMERS ||--o{ SALES : places
    SALES ||--|{ SALE_ITEMS : contains
    SALES ||--|| INVOICES : produces
```

---

## 3. Table Specifications

### 3.1 `businesses` (Tenant & Store Settings)
Replaces hardcoded `DEVA` logo and `$` currency across `index.html` and `sales.js`.

| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK, DEFAULT gen_random_uuid()` | Tenant identifier |
| `name` | `VARCHAR(150)` | `NOT NULL` | Displayed on invoices & header |
| `logo_url` | `VARCHAR(500)` | `NULL` | Optional stored logo path |
| `currency_code` | `CHAR(3)` | `NOT NULL, DEFAULT 'USD'` | ISO 4217 (e.g. `USD`, `INR`, `EUR`) |
| `tax_rate_percent` | `NUMERIC(5,2)` | `NOT NULL, DEFAULT 0.00` | Default GST/VAT/Sales tax |
| `invoice_prefix` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'INV'` | Used in sequential numbering |
| `address` | `TEXT` | `NULL` | Printed on invoice PDFs |
| `phone` | `VARCHAR(30)` | `NULL` | Business contact |
| `email` | `VARCHAR(255)` | `NULL` | Business contact email |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

---

### 3.2 `users`
Replaces `localStorage['users']` and `localStorage['currentUser']`.

| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK, DEFAULT gen_random_uuid()` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `full_name` | `VARCHAR(120)` | `NOT NULL` | |
| `email` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | Lowercased on write |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` | BCrypt/Argon2 hash (never `djb2`) |
| `role` | `VARCHAR(20)` | `NOT NULL, CHECK (role IN ('ADMIN','MANAGER','CASHIER'))` | RBAC role |
| `is_active` | `BOOLEAN` | `NOT NULL, DEFAULT TRUE` | Soft disable |
| `last_login_at` | `TIMESTAMPTZ` | `NULL` | Replaces mock login alert timestamp |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | Maps to legacy `createdAt` |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

**Indexes:** `idx_users_business_id (business_id)`, unique index on `LOWER(email)`.

---

### 3.3 `refresh_tokens` & `password_reset_tokens`

**`refresh_tokens`**
| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `user_id` | `UUID` | `FK -> users(id) ON DELETE CASCADE, NOT NULL` | |
| `token_hash` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | SHA-256 hash of opaque token |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | |
| `revoked_at` | `TIMESTAMPTZ` | `NULL` | Set on logout/rotation |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

**`password_reset_tokens`** (replaces `console.log` stub in `auth.js:121-134`)
| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `user_id` | `UUID` | `FK -> users(id) ON DELETE CASCADE, NOT NULL` | |
| `token_hash` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | Single-use hashed reset token |
| `expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Short TTL (e.g., 15–30 mins) |
| `used_at` | `TIMESTAMPTZ` | `NULL` | |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

---

### 3.4 `products`
Replaces `localStorage['products']`. Fixes negative stock & initial-vs-available ambiguity.

| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK, DEFAULT gen_random_uuid()` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `sku` | `VARCHAR(64)` | `NOT NULL` | Unique per business |
| `name` | `VARCHAR(200)` | `NOT NULL` | |
| `category` | `VARCHAR(100)` | `NULL` | For filtering & AI grouping |
| `description` | `TEXT` | `NULL` | |
| `unit_price` | `NUMERIC(12,2)` | `NOT NULL, CHECK (unit_price >= 0)` | Selling price |
| `cost_price` | `NUMERIC(12,2)` | `NULL, CHECK (cost_price >= 0)` | Optional for margin analytics |
| `stock_quantity` | `INTEGER` | `NOT NULL, CHECK (stock_quantity >= 0)` | Current available on-hand stock |
| `reorder_level` | `INTEGER` | `NOT NULL, DEFAULT 5, CHECK (reorder_level >= 0)` | Low-stock alert threshold |
| `is_archived` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | Soft-delete preserves historical links |
| `version` | `BIGINT` | `NOT NULL, DEFAULT 0` | JPA `@Version` optimistic locking |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

**Indexes:** `uq_products_business_sku UNIQUE (business_id, sku)`, `idx_products_business_active (business_id, is_archived)`.

---

### 3.5 `stock_movements` (Inventory Audit Ledger)
New table solving the legacy flaw where stock was derived dynamically by summing `sales`.

| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `product_id` | `UUID` | `FK -> products(id), NOT NULL` | |
| `user_id` | `UUID` | `FK -> users(id), NOT NULL` | Actor |
| `movement_type` | `VARCHAR(30)` | `NOT NULL` | `INITIAL`, `RESTOCK`, `SALE`, `ADJUSTMENT`, `RETURN` |
| `quantity_delta` | `INTEGER` | `NOT NULL` | Positive for additions, negative for deductions |
| `balance_after` | `INTEGER` | `NOT NULL, CHECK (balance_after >= 0)` | Running snapshot |
| `reference_id` | `UUID` | `NULL` | e.g., `sale_id` |
| `reason` | `VARCHAR(255)` | `NULL` | |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

**Indexes:** `idx_stock_movements_product_date (product_id, created_at DESC)`.

---

### 3.6 `customers`
New table enabling repeat customer billing and AI customer insights.

| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `name` | `VARCHAR(150)` | `NOT NULL` | |
| `email` | `VARCHAR(255)` | `NULL` | |
| `phone` | `VARCHAR(30)` | `NULL` | |
| `address` | `TEXT` | `NULL` | |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

---

### 3.7 `sales` & `sale_items`
Replaces single-item `localStorage['sales']`.

**`sales`**
| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `cashier_id` | `UUID` | `FK -> users(id), NOT NULL` | Staff member who processed sale |
| `customer_id` | `UUID` | `FK -> customers(id), NULL` | Nullable for walk-in customer |
| `idempotency_key` | `VARCHAR(100)` | `NULL` | Prevents duplicate checkout retries |
| `subtotal_amount` | `NUMERIC(12,2)` | `NOT NULL, CHECK (subtotal_amount >= 0)` | |
| `tax_amount` | `NUMERIC(12,2)` | `NOT NULL, DEFAULT 0.00` | |
| `discount_amount` | `NUMERIC(12,2)` | `NOT NULL, DEFAULT 0.00` | |
| `total_amount` | `NUMERIC(12,2)` | `NOT NULL, CHECK (total_amount >= 0)` | Authoritative total |
| `payment_method` | `VARCHAR(30)` | `NOT NULL, DEFAULT 'CASH'` | `CASH`, `CARD`, `UPI`, `BANK_TRANSFER` |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'COMPLETED'` | `COMPLETED`, `CANCELLED`, `REFUNDED` |
| `sold_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

**Indexes:** `idx_sales_business_sold_at (business_id, sold_at DESC)`, `uq_sales_idempotency UNIQUE (business_id, idempotency_key)`.

**`sale_items`**
| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `sale_id` | `UUID` | `FK -> sales(id) ON DELETE CASCADE, NOT NULL` | |
| `product_id` | `UUID` | `FK -> products(id) ON DELETE RESTRICT, NOT NULL` | Prevents hard delete of sold products |
| `product_name_snapshot` | `VARCHAR(200)` | `NOT NULL` | Preserved even if product is renamed |
| `unit_price_snapshot` | `NUMERIC(12,2)` | `NOT NULL` | Preserved even if product price changes |
| `quantity` | `INTEGER` | `NOT NULL, CHECK (quantity > 0)` | |
| `line_total` | `NUMERIC(12,2)` | `NOT NULL` | `unit_price_snapshot * quantity` |

**Indexes:** `idx_sale_items_sale_id (sale_id)`, `idx_sale_items_product_id (product_id)`.

---

### 3.8 `invoices`
Replaces `localStorage['bills']`.

| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `sale_id` | `UUID` | `FK -> sales(id), NOT NULL, UNIQUE` | 1:1 with Sale |
| `invoice_number` | `VARCHAR(50)` | `NOT NULL` | Sequential per business (`INV-2026-00001`) |
| `business_name_snapshot` | `VARCHAR(150)` | `NOT NULL` | Preserves branding at issuance |
| `currency_snapshot` | `CHAR(3)` | `NOT NULL` | |
| `customer_name_snapshot` | `VARCHAR(150)` | `NULL` | `"Walk-in Customer"` if null |
| `total_amount` | `NUMERIC(12,2)` | `NOT NULL` | |
| `status` | `VARCHAR(20)` | `NOT NULL, DEFAULT 'PAID'` | `ISSUED`, `PAID`, `VOID` |
| `issued_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

**Indexes:** `uq_invoices_business_number UNIQUE (business_id, invoice_number)`, `idx_invoices_business_issued (business_id, issued_at DESC)`.

---

### 3.9 `ai_insights` & `audit_logs`

**`ai_insights`** (persisted forecasts, anomaly alerts, and reorder warnings from FastAPI)
| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `product_id` | `UUID` | `FK -> products(id), NULL` | Optional product scope |
| `insight_type` | `VARCHAR(40)` | `NOT NULL` | `REORDER_ALERT`, `DEMAND_FORECAST`, `REVENUE_ANOMALY` |
| `severity` | `VARCHAR(20)` | `NOT NULL` | `INFO`, `WARNING`, `CRITICAL` |
| `title` | `VARCHAR(200)` | `NOT NULL` | |
| `summary` | `TEXT` | `NOT NULL` | |
| `payload_json` | `JSONB` | `NOT NULL` | Forecast series / metrics |
| `is_acknowledged` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | |
| `generated_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |
| `expires_at` | `TIMESTAMPTZ` | `NULL` | |

**`audit_logs`**
| Column | Type | Constraints | Notes |
| --- | --- | --- | --- |
| `id` | `UUID` | `PK` | |
| `business_id` | `UUID` | `FK -> businesses(id), NOT NULL` | |
| `actor_user_id` | `UUID` | `FK -> users(id), NULL` | |
| `action` | `VARCHAR(80)` | `NOT NULL` | e.g., `USER_LOGIN`, `PRODUCT_UPDATED`, `SALE_VOIDED` |
| `entity_type` | `VARCHAR(50)` | `NOT NULL` | |
| `entity_id` | `UUID` | `NULL` | |
| `ip_address` | `VARCHAR(45)` | `NULL` | Real client IP (replaces hardcoded `192.168.1.100`) |
| `metadata_json` | `JSONB` | `NULL` | |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL, DEFAULT NOW()` | |

---

## 4. Flyway Migration Plan

| Migration File | Scope |
| --- | --- |
| `V1__init_core_auth_tables.sql` | `businesses`, `users`, `refresh_tokens`, `password_reset_tokens`, `audit_logs` |
| `V2__init_products_and_inventory.sql` | `products`, `stock_movements`, `customers` |
| `V3__init_sales_and_invoices.sql` | `sales`, `sale_items`, `invoices`, invoice sequence helper |
| `V4__init_ai_insights.sql` | `ai_insights` + analytical composite indexes for time-series queries |

### Legacy `localStorage` Data Import Strategy (Optional Phase 3 Utility)
Since existing users have data solely in browser `localStorage`, an optional **"Import Legacy Data"** tool in Settings can accept exported JSON from `localStorage` (`products`, `sales`, `bills`) and map it via a one-time backend import endpoint into `products` (creating `INITIAL` stock movements) and historical `sales`/`invoices` without duplicating records.
