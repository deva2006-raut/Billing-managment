# Legacy-to-SmartBiz Feature Mapping

This document traces every verified component, DOM element, JavaScript method, and `localStorage` entity in the legacy Billing Management repository to its SmartBiz target counterpart, ensuring **100% feature parity** alongside resolution of all audited bugs and security gaps.

---

## 1. Module & File Mapping

| Legacy File | Legacy Responsibility | SmartBiz Target Module(s) |
| --- | --- | --- |
| `index.html` | Monolithic shell (`#auth-container`, `#app-container`, 7 `.page` divs) | `frontend/src/App.tsx`, `routes/`, `layouts/MainLayout.tsx`, `pages/*` |
| `style.css` | Global styles, layout, cards, tables, responsive rules | `frontend/src/styles/` (Tailwind CSS / modular component styles, responsive drawer) |
| `auth.js` | `Auth` class, `djb2` hash, `localStorage` login/signup, mock alerts | `frontend/src/features/auth/*` + `backend/.../auth/*` (Spring Security + JWT + BCrypt) |
| `app.js` | `App` class, nav routing, `localStorage` helpers, `updateDashboard()` | `frontend/src/components/Sidebar.tsx`, `features/dashboard/*` + `backend/.../report/*` |
| `products.js` | `ProductsManager`, table rendering, broken `editProduct`, `deleteProduct` | `frontend/src/features/products/*` + `backend/.../product/*` |
| `sales.js` | `SalesManager`, single-item sale form, price preview, PDF auto-download | `frontend/src/features/sales/*` + `backend/.../sale/*` |
| `bills.js` | `BillsManager`, bill cards list, duplicate PDF generator | `frontend/src/features/invoices/*` + `backend/.../invoice/*` |
| `reports.js` | `ReportsManager`, 3 KPI cards, date-wise table | `frontend/src/features/reports/*` + `backend/.../report/*` |
| `localStorage` | `users`, `currentUser`, `products`, `sales`, `bills` | PostgreSQL tables (`users`, `businesses`, `products`, `stock_movements`, `sales`, `sale_items`, `invoices`) |
| *(Not present)* | AI forecasting, reorder intelligence, anomaly detection, business Q&A | `ai-service/` (Python + FastAPI) + `frontend/src/features/ai/*` |

---

## 2. Granular Feature & Parity Mapping

### 2.1 Authentication & Profile (`auth.js`, `index.html:12-35, 260-268`)

| Legacy Feature / Method | Status in Legacy | SmartBiz Target Equivalent | Resolution / Upgrade |
| --- | --- | --- | --- |
| Login form (`Auth.login`) | Working (insecure) | `POST /api/v1/auth/login` + `LoginPage.tsx` | Replaces `djb2` + `localStorage` with BCrypt + JWT + refresh cookie. |
| Signup form (`Auth.signup`) | Working (insecure) | `POST /api/v1/auth/register` + `RegisterPage.tsx` | Creates isolated `Business` + `ADMIN` user; enforces password policy. |
| Logout (`Auth.logout`) | Partial (data stays in DOM/storage) | `POST /api/v1/auth/logout` | Revokes refresh token, clears client auth state & query cache. |
| Forgot Password (`Auth.handleForgotPassword`) | Mock stub (`console.log`) | `POST /api/v1/auth/forgot-password` & `/reset-password` | Real hashed `password_reset_tokens` with expiry. |
| Login Alert (`Auth.sendLoginAlert`, `getMockIP`) | Mock stub + reload `alert()` bug | `audit_logs` (`last_login_at`, real IP) + non-blocking UI notice | Removes annoying reload `alert()` (`BUG-08`). |
| Profile page (`#profile-email`, `#profile-created`) | Working | `GET /api/v1/auth/me` + `ProfilePage.tsx` | Adds role display, full name edit, password change, and business settings. |

### 2.2 Dashboard (`app.js:52-93`, `index.html:88-136`)

| Legacy KPI Card | Legacy Formula (`app.js`) | SmartBiz Target Formula (`GET /api/v1/dashboard/summary`) |
| --- | --- | --- |
| Total Products (`#total-products`) | `products.length` | `COUNT(products WHERE is_archived = false)` |
| Available Products (`#available-products`) | `sum(max(0, product.quantity - sold))` | `SUM(products.stock_quantity)` |
| Sold Products (`#sold-products`) | `sum(soldQuantities[existingProduct.id])` (drops deleted products!) | `SUM(sale_items.quantity)` for `COMPLETED` sales |
| Total Stock Value (`#total-stock-value`) | `sum(product.price * product.quantity)` (uses initial qty!) | `SUM(products.unit_price * products.stock_quantity)` (remaining value!) |
| Total Sales Amount (`#total-sales-amount`) | `sum(currentProduct.price * sale.quantity)` (corrupted by edits/deletes!) | `SUM(sales.total_amount)` using immutable `sale_items` snapshots |
| *(New)* AI Alerts Banner | N/A | Low-stock reorder alerts & revenue anomaly highlights from FastAPI |

### 2.3 Product Management (`products.js`, `index.html:139-185`)

| Legacy Feature / Method | Status in Legacy | SmartBiz Target Equivalent |
| --- | --- | --- |
| List Products (`loadProducts`, `createProductRow`) | Working (XSS vulnerable via `innerHTML`) | `GET /api/v1/products` + `ProductsPage.tsx` (React escaped table + search/pagination) |
| Add Product (`handleAddProduct`) | Working (no negative validation) | `POST /api/v1/products` + `ProductFormModal.tsx` (Zod/Bean Validation) |
| Edit Product (`editProduct`) | **Broken** (`BUG-02`: creates duplicate) | `PUT /api/v1/products/{id}` (updates existing record cleanly by UUID) |
| Delete Product (`deleteProduct`) | **Unsafe** (`BUG-03`: orphans sales) | `DELETE /api/v1/products/{id}` (soft-archives if referenced by `sale_items`) |
| Available Stock (`available / quantity`) | Derived from `sales` array | Dedicated `stock_quantity` column + `stock_movements` audit ledger |

### 2.4 Sales & Billing (`sales.js`, `bills.js`, `index.html:188-220`)

| Legacy Feature / Method | Status in Legacy | SmartBiz Target Equivalent |
| --- | --- | --- |
| Product dropdown (only `available > 0`) | Working | Searchable product picker showing `stockQuantity > 0` |
| Live Total Price (`updateSalePrice`) | Working | Real-time cart preview (subtotal, tax, discount) verified by server on submit |
| Complete Sale (`handleSaleSubmit`) | Single product only; non-atomic | `POST /api/v1/sales` (multi-line POS cart, `@Transactional` stock lock, `Idempotency-Key`) |
| Generate Bill (`generateBill`) | `BILL-${Date.now()}`, hardcoded `logo: 'DEVA'` | Sequential `INV-YYYY-NNNNN`, dynamic business name/logo/currency |
| Bills List (`BillsManager.loadBills`) | Working (XSS vulnerable via `innerHTML`) | `GET /api/v1/invoices` + `InvoicesPage.tsx` (filterable & paginated) |
| PDF Download (`downloadBillPDF` & `generateBillPDF`) | Duplicated across 2 files; relies on CDN `jsPDF` | Unified `GET /api/v1/invoices/{id}/pdf` server-rendered PDF |

### 2.5 Reports (`reports.js`, `index.html:223-257`)

| Legacy Feature / Method | Status in Legacy | SmartBiz Target Equivalent |
| --- | --- | --- |
| Total Products Added (`#report-total-products`) | Working | `GET /api/v1/dashboard/summary` / `ReportsPage.tsx` |
| Total Products Sold (`#report-total-sold`) | Working (diverged from Dashboard) | Authoritative server aggregation matching Dashboard |
| Total Revenue (`#report-total-revenue`) | Working (diverged from Dashboard) | Authoritative `SUM(sales.total_amount)` matching Dashboard |
| Date-wise Sales (`loadSalesReport`) | **Locale sort bug** (`BUG-06`) & XSS | `GET /api/v1/reports/sales` sorted by ISO-8601 `sold_at DESC` + date-range picker + CSV export |
| *(New)* AI Analytics | N/A | Demand Forecast, Reorder Planner, Anomaly Feed, AI Assistant |
