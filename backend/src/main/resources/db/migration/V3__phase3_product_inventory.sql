-- Phase 3: Product, Category & Inventory Management Enhancements
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL).

-- 1. Categories: add active status flag for safe deactivation
ALTER TABLE categories ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

CREATE INDEX idx_categories_business_active ON categories (business_id, is_active);

-- 2. Products: add barcode, unit of measure, and is_active flag
ALTER TABLE products ADD COLUMN barcode VARCHAR(100);
ALTER TABLE products ADD COLUMN unit VARCHAR(32) NOT NULL DEFAULT 'PCS';
ALTER TABLE products ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE products ADD CONSTRAINT uq_products_business_barcode UNIQUE (business_id, barcode);
CREATE INDEX idx_products_business_active ON products (business_id, is_active);
CREATE INDEX idx_products_business_category ON products (business_id, category_id);

-- 3. Inventory Transactions: add previous_quantity, reference_type, and STOCK_IN / STOCK_OUT types
ALTER TABLE inventory_transactions ADD COLUMN previous_quantity INTEGER NOT NULL DEFAULT 0;
ALTER TABLE inventory_transactions ADD COLUMN reference_type VARCHAR(50);

ALTER TABLE inventory_transactions DROP CONSTRAINT chk_inv_tx_type;
ALTER TABLE inventory_transactions ADD CONSTRAINT chk_inv_tx_type
    CHECK (transaction_type IN ('INITIAL', 'RESTOCK', 'SALE', 'ADJUSTMENT', 'RETURN', 'STOCK_IN', 'STOCK_OUT'));

ALTER TABLE inventory_transactions ADD CONSTRAINT chk_inv_tx_prev_qty CHECK (previous_quantity >= 0);

CREATE INDEX idx_inv_tx_business_type_date ON inventory_transactions (business_id, transaction_type, created_at);
