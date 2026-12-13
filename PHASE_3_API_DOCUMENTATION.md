# SmartBiz Phase 3 API Documentation

Base URL: `/api/v1`  
Authentication: `Authorization: Bearer <accessToken>` + CSRF `X-XSRF-TOKEN` header for mutating requests (`POST`, `PUT`, `DELETE`).  
Tenant Context: Derived automatically from the authenticated user's active business membership (`business_id` is never accepted from request payloads).  
Error Format: RFC 7807 `ProblemDetail` (`status`, `title`, `detail`, `errors`).

---

## 1. Categories API (`/api/v1/categories`)

### `GET /api/v1/categories`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Query Params:**
  - `search` (optional string)
  - `active` (optional boolean)
  - `page` (default `0`), `size` (default `20`)
- **Response (`200 OK`):** `PageResponse<CategoryResponse>`

### `POST /api/v1/categories`
- **Access:** `OWNER`, `ADMIN`
- **Request Body:**
  ```json
  {
    "name": "Beverages",
    "description": "Hot and cold drinks"
  }
  ```
- **Validation:** `name` required (2–100 chars, unique per business); `description` max 255 chars.
- **Responses:** `201 Created`, `400 Bad Request`, `403 Forbidden`, `409 Conflict` (duplicate name)

### `GET /api/v1/categories/{id}`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Responses:** `200 OK` (`CategoryResponse`), `404 Not Found` (if missing or owned by another business)

### `PUT /api/v1/categories/{id}`
- **Access:** `OWNER`, `ADMIN`
- **Request Body:** `{ "name": "...", "description": "...", "active": true }`
- **Responses:** `200 OK`, `404 Not Found`, `409 Conflict` (duplicate name or invalid deactivation with active products)

### `DELETE /api/v1/categories/{id}`
- **Access:** `OWNER`, `ADMIN`
- **Behavior:** Soft-deactivates the category (`active = false`). Rejects with `409 Conflict` if active products remain assigned to the category.
- **Responses:** `200 OK` (`CategoryResponse`), `404 Not Found`, `409 Conflict`

---

## 2. Products API (`/api/v1/products`)

### `GET /api/v1/products`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Query Params:**
  - `search` (matches name, SKU, or barcode)
  - `categoryId` (UUID)
  - `active` (boolean)
  - `lowStockOnly` (boolean)
  - `page` (default `0`), `size` (default `20`)
  - `sortBy` (`name`, `sellingPrice`, `stockQuantity`, `createdAt`), `sortDir` (`asc`, `desc`)
- **Response (`200 OK`):** `PageResponse<ProductResponse>`

### `POST /api/v1/products`
- **Access:** `OWNER`, `ADMIN`
- **Request Body:**
  ```json
  {
    "categoryId": "uuid-or-null",
    "name": "Espresso Beans 1kg",
    "description": "Whole roasted Arabica beans",
    "sku": "COF-ESP-001",
    "barcode": "890123456001",
    "costPrice": 10.00,
    "sellingPrice": 22.00,
    "stockQuantity": 4,
    "lowStockThreshold": 5,
    "unit": "bag"
  }
  ```
- **Notes:** Opening `stockQuantity > 0` automatically records an audit transaction in `inventory_transactions`.
- **Responses:** `201 Created`, `400 Bad Request`, `403 Forbidden`, `404 Not Found` (cross-business or missing category), `409 Conflict` (duplicate SKU or barcode)

### `GET /api/v1/products/{id}`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Responses:** `200 OK` (`ProductResponse`), `404 Not Found`

### `PUT /api/v1/products/{id}`
- **Access:** `OWNER`, `ADMIN`
- **Request Body:** `{ "categoryId": "...", "name": "...", "description": "...", "sku": "...", "barcode": "...", "costPrice": 10.00, "sellingPrice": 22.00, "lowStockThreshold": 5, "unit": "bag", "active": true }`
- **Notes:** `stockQuantity` cannot be mutated directly via product update; use `/api/v1/inventory/*` endpoints.
- **Responses:** `200 OK`, `404 Not Found`, `409 Conflict`

### `DELETE /api/v1/products/{id}`
- **Access:** `OWNER`, `ADMIN`
- **Behavior:** Soft-deactivates product (`active = false`), preserving product metadata and audit history.
- **Responses:** `200 OK` (`ProductResponse`), `404 Not Found`

---

## 3. Inventory API (`/api/v1/inventory`)

### `GET /api/v1/inventory`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Query Params:** `search`, `categoryId`, `lowStockOnly`, `page`, `size`, `sortBy`, `sortDir`
- **Response (`200 OK`):** `InventoryOverviewResponse` (`totalActiveProducts`, `lowStockCount`, `outOfStockCount`, `totalUnitsOnHand`, `totalSellingValue`, `totalCostValue`, `products`)

### `GET /api/v1/inventory/transactions`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Query Params:** `productId`, `type` (`STOCK_IN`, `STOCK_OUT`, `ADJUSTMENT`, `INITIAL`, `RESTOCK`, `SALE`, `RETURN`), `from` (`YYYY-MM-DD` or ISO-8601), `to` (`YYYY-MM-DD` or ISO-8601), `page`, `size`
- **Response (`200 OK`):** `PageResponse<InventoryTransactionResponse>`

### `POST /api/v1/inventory/stock-in`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Request Body:** `{ "productId": "uuid", "quantity": 10, "reason": "Vendor delivery PO-101", "referenceType": "PO", "referenceId": "optional-uuid" }`
- **Responses:** `201 Created` (`InventoryTransactionResponse`), `400 Bad Request` (`quantity <= 0` or inactive product), `404 Not Found`

### `POST /api/v1/inventory/stock-out`
- **Access:** `OWNER`, `ADMIN`, `STAFF`
- **Request Body:** `{ "productId": "uuid", "quantity": 3, "reason": "Sample dispatch" }`
- **Responses:** `201 Created` (`InventoryTransactionResponse`), `400 Bad Request` (`quantity <= 0`), `409 Conflict` (insufficient stock / negative stock prevented), `404 Not Found`

### `POST /api/v1/inventory/adjustments`
- **Access:** `OWNER`, `ADMIN` only (`STAFF` receives `403 Forbidden`)
- **Request Body:** `{ "productId": "uuid", "newQuantity": 9, "reason": "Cycle count reconciliation" }`
- **Responses:** `201 Created` (`InventoryTransactionResponse`), `400 Bad Request` (`newQuantity < 0` or missing reason), `403 Forbidden`, `404 Not Found`
