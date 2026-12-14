-- Phase 4: POS Billing, Customer GST/State Metadata, Invoice Snapshots, Tax Breakdown & Payments
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL).

-- 1. Businesses: add GSTIN, supply state code, and concurrency-safe sequential invoice counter
ALTER TABLE businesses ADD COLUMN gstin VARCHAR(15);
ALTER TABLE businesses ADD COLUMN state_code VARCHAR(50);
ALTER TABLE businesses ADD COLUMN next_invoice_number BIGINT NOT NULL DEFAULT 1;
ALTER TABLE businesses ADD CONSTRAINT chk_businesses_next_inv CHECK (next_invoice_number >= 1);

-- 2. Customers: add customer_code, GSTIN, state_code, and active flag for soft deactivation
ALTER TABLE customers ADD COLUMN customer_code VARCHAR(50);
ALTER TABLE customers ADD COLUMN gstin VARCHAR(15);
ALTER TABLE customers ADD COLUMN state_code VARCHAR(50);
ALTER TABLE customers ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE customers ADD CONSTRAINT uq_customers_business_code UNIQUE (business_id, customer_code);
CREATE INDEX idx_customers_business_active ON customers (business_id, is_active);

-- 3. Products: add product-level GST tax rate and inclusive/exclusive pricing flag
ALTER TABLE products ADD COLUMN tax_rate_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE products ADD COLUMN tax_inclusive BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE products ADD CONSTRAINT chk_products_tax_rate CHECK (tax_rate_percent >= 0 AND tax_rate_percent <= 100);

-- 4. Invoices: expand lifecycle statuses, add GST breakdown, balances, idempotency, snapshots, and cancellation fields
ALTER TABLE invoices DROP CONSTRAINT chk_invoices_status;
ALTER TABLE invoices ADD CONSTRAINT chk_invoices_status
    CHECK (status IN ('DRAFT', 'ISSUED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED', 'VOID'));

ALTER TABLE invoices ADD COLUMN currency_code VARCHAR(3) NOT NULL DEFAULT 'USD';
ALTER TABLE invoices ADD COLUMN idempotency_key VARCHAR(100);
ALTER TABLE invoices ADD COLUMN supply_type VARCHAR(20) NOT NULL DEFAULT 'INTRA_STATE';
ALTER TABLE invoices ADD COLUMN taxable_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoices ADD COLUMN cgst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoices ADD COLUMN sgst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoices ADD COLUMN igst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoices ADD COLUMN paid_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoices ADD COLUMN balance_due NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoices ADD COLUMN stock_deducted BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE invoices ADD COLUMN business_name_snapshot VARCHAR(150);
ALTER TABLE invoices ADD COLUMN business_address_snapshot VARCHAR(500);
ALTER TABLE invoices ADD COLUMN business_phone_snapshot VARCHAR(30);
ALTER TABLE invoices ADD COLUMN business_email_snapshot VARCHAR(255);
ALTER TABLE invoices ADD COLUMN business_gstin_snapshot VARCHAR(15);
ALTER TABLE invoices ADD COLUMN business_state_snapshot VARCHAR(50);

ALTER TABLE invoices ADD COLUMN customer_name_snapshot VARCHAR(150);
ALTER TABLE invoices ADD COLUMN customer_phone_snapshot VARCHAR(30);
ALTER TABLE invoices ADD COLUMN customer_email_snapshot VARCHAR(255);
ALTER TABLE invoices ADD COLUMN customer_address_snapshot VARCHAR(500);
ALTER TABLE invoices ADD COLUMN customer_gstin_snapshot VARCHAR(15);
ALTER TABLE invoices ADD COLUMN customer_state_snapshot VARCHAR(50);

ALTER TABLE invoices ADD COLUMN notes VARCHAR(500);
ALTER TABLE invoices ADD COLUMN cancelled_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE invoices ADD COLUMN cancelled_by_user_id UUID;
ALTER TABLE invoices ADD COLUMN cancellation_reason VARCHAR(500);

ALTER TABLE invoices ADD CONSTRAINT uq_invoices_business_idempotency UNIQUE (business_id, idempotency_key);
ALTER TABLE invoices ADD CONSTRAINT fk_invoices_cancelled_by FOREIGN KEY (cancelled_by_user_id) REFERENCES users (id);
ALTER TABLE invoices ADD CONSTRAINT chk_invoices_supply_type CHECK (supply_type IN ('INTRA_STATE', 'INTER_STATE'));
ALTER TABLE invoices ADD CONSTRAINT chk_invoices_paid_amount CHECK (paid_amount >= 0);
ALTER TABLE invoices ADD CONSTRAINT chk_invoices_balance_due CHECK (balance_due >= 0);

CREATE INDEX idx_invoices_business_status ON invoices (business_id, status);
CREATE INDEX idx_invoices_business_customer ON invoices (business_id, customer_id);

-- 5. Invoice Items: store SKU, unit, tax mode/rate, discount, and GST breakdown snapshots
ALTER TABLE invoice_items ADD COLUMN sku_snapshot VARCHAR(64);
ALTER TABLE invoice_items ADD COLUMN unit_snapshot VARCHAR(32);
ALTER TABLE invoice_items ADD COLUMN tax_inclusive BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE invoice_items ADD COLUMN tax_rate_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoice_items ADD COLUMN discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoice_items ADD COLUMN taxable_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoice_items ADD COLUMN cgst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoice_items ADD COLUMN sgst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoice_items ADD COLUMN igst_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;
ALTER TABLE invoice_items ADD COLUMN tax_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00;

-- 6. Payments: add optional payment notes and business paid_at index
ALTER TABLE payments ADD COLUMN notes VARCHAR(500);
CREATE INDEX idx_payments_business_paid_at ON payments (business_id, paid_at);
