# SmartBiz Phase 4 API Documentation

Base URL: `/api/v1`  
Authentication: `Authorization: Bearer <accessToken>` + CSRF `X-XSRF-TOKEN` header where applicable.  
Tenant Context: Resolved strictly from the authenticated user's active membership (`business_id` from client payloads is never trusted).  
Errors: RFC 7807 `ProblemDetail`.

---

## 1. Customers (`/api/v1/customers`)

- **`GET /api/v1/customers`** (`OWNER`, `ADMIN`, `STAFF`): Paginated listing (`search`, `active`, `page`, `size`).
- **`POST /api/v1/customers`** (`OWNER`, `ADMIN`, `STAFF`): Creates customer with email/phone/GSTIN validation and auto-generated `CUST-xxxx` code when `customerCode` is omitted. Rejects duplicates (`409 Conflict`).
- **`GET /api/v1/customers/{id}`** (`OWNER`, `ADMIN`, `STAFF`): Retrieves business-scoped customer (`404` across tenants).
- **`GET /api/v1/customers/{id}/invoices`** (`OWNER`, `ADMIN`, `STAFF`): Paginated customer purchase history.
- **`PUT /api/v1/customers/{id}`** (`OWNER`, `ADMIN`, `STAFF`): Updates customer profile and active state.
- **`DELETE /api/v1/customers/{id}`** (`OWNER`, `ADMIN`): Soft-deactivates customer (`STAFF` receives `403 Forbidden`).

---

## 2. Business Tax Profile (`/api/v1/businesses/{businessId}`)

- **`PUT /api/v1/businesses/{businessId}`** (`OWNER`, `ADMIN`): Updates `name`, `taxRatePercent`, `invoicePrefix`, `address`, `phone`, `email`, `gstin`, and `stateCode`.

---

## 3. POS (`/api/v1/pos`)

- **`GET /api/v1/pos/products`** (`OWNER`, `ADMIN`, `STAFF`): Lists active sellable products (`search`, `categoryId`, `page`, `size`).
- **`POST /api/v1/pos/checkout`** (`OWNER`, `ADMIN`, `STAFF`):
  - **Body (`CheckoutRequest`):** `{ customerId?, items: [{ productId, quantity, discountAmount? }], discountAmount?, supplyStateCode?, idempotencyKey?, notes?, initialPayment?: { amount, paymentMethod, referenceCode?, notes? } }`
  - **Rules:**
    - Cannot create `DRAFT` invoices (`400 Bad Request`).
    - Discounts (`> 0`) restricted to `OWNER` / `ADMIN` (`STAFF` receives `403 Forbidden`).
    - Deduplicates repeated submissions with matching `idempotencyKey` without deducting stock twice.
    - Locks `Business` (for sequential `invoiceNumber`) and `Product` rows (`PESSIMISTIC_WRITE`), verifies active status & sufficient stock, deducts stock atomically, logs `STOCK_OUT` inventory ledger transactions referencing the invoice ID, snapshots business/customer/items/GST, and records optional initial payment.
  - **Response (`201 Created`):** `InvoiceResponse`

---

## 4. Invoices (`/api/v1/invoices`)

- **`GET /api/v1/invoices`** (`OWNER`, `ADMIN`, `STAFF`): Paginated listing (`search`, `status`, `customerId`, `from`, `to`, `page`, `size`).
- **`POST /api/v1/invoices`** (`OWNER`, `ADMIN`, `STAFF`): Creates a `DRAFT` (no stock deduction) or `ISSUED` invoice.
- **`GET /api/v1/invoices/{id}`** (`OWNER`, `ADMIN`, `STAFF`): Full invoice details including item snapshots and payment records.
- **`POST /api/v1/invoices/{id}/issue`** (`OWNER`, `ADMIN`, `STAFF`): Transitions a `DRAFT` invoice to `ISSUED` and deducts inventory atomically.
- **`POST /api/v1/invoices/{id}/cancel`** (`OWNER`, `ADMIN`): Cancels invoice with required `reason` (`STAFF` receives `403 Forbidden`). Restores deducted stock once via `RETURN` inventory transactions.
- **`GET /api/v1/invoices/{id}/pdf`** (`OWNER`, `ADMIN`, `STAFF`): Streams `application/pdf` (`{invoiceNumber}.pdf`) rendered from persisted invoice snapshots.
- **`POST /api/v1/invoices/{id}/payments`** (`OWNER`, `ADMIN`, `STAFF`): Records partial or final payment (`CASH`, `UPI`, `CARD`, `BANK_TRANSFER`) up to `balanceDue`, updating invoice status (`PARTIALLY_PAID` / `PAID`).

---

## 5. Payments (`/api/v1/payments`)

- **`GET /api/v1/payments`** (`OWNER`, `ADMIN`, `STAFF`): Paginated payment ledger (`invoiceId`, `method`, `from`, `to`, `page`, `size`).
