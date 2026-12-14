-- Phase 5: Analytics Indexes, Historical Cost Snapshot Column & Auditable Expense Status
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL).
-- IMPORTANT: Historical invoice_items.cost_price_snapshot is intentionally left NULL (no backfill).

-- 1. Invoice Items: nullable cost snapshot captured ONLY for new invoices at checkout
ALTER TABLE invoice_items ADD COLUMN cost_price_snapshot NUMERIC(12, 2);
ALTER TABLE invoice_items ADD CONSTRAINT chk_invoice_items_cost_snapshot
    CHECK (cost_price_snapshot IS NULL OR cost_price_snapshot >= 0);

-- 2. Expenses: soft-cancellation / deactivation lifecycle and audit trail (no hard deletes)
ALTER TABLE expenses ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE expenses ADD COLUMN cancelled_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE expenses ADD COLUMN cancelled_by_user_id UUID;
ALTER TABLE expenses ADD COLUMN cancellation_reason VARCHAR(500);

ALTER TABLE expenses ADD CONSTRAINT chk_expenses_status CHECK (status IN ('ACTIVE', 'CANCELLED'));
ALTER TABLE expenses ADD CONSTRAINT fk_expenses_cancelled_by FOREIGN KEY (cancelled_by_user_id) REFERENCES users (id);

-- 3. Analytics composite indexes for business-scoped date-range aggregation
CREATE INDEX idx_invoices_business_status_issued ON invoices (business_id, status, issued_at);
CREATE INDEX idx_expenses_business_status_date ON expenses (business_id, status, incurred_on);
CREATE INDEX idx_expenses_business_cat_date ON expenses (business_id, category, incurred_on);
CREATE INDEX idx_inv_tx_business_type_prod ON inventory_transactions (business_id, transaction_type, product_id, created_at);
