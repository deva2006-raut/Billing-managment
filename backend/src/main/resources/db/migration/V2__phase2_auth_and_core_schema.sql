-- Phase 2: Authentication, Multi-Business Membership, and Core Domain Schema
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL) for validation/tests.

CREATE TABLE users (
    id UUID PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    last_login_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE businesses (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    currency_code VARCHAR(3) NOT NULL DEFAULT 'USD',
    tax_rate_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    invoice_prefix VARCHAR(20) NOT NULL DEFAULT 'INV',
    address VARCHAR(500),
    phone VARCHAR(30),
    email VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE business_memberships (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    business_id UUID NOT NULL,
    role VARCHAR(20) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_membership_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_membership_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT uq_membership_user_business UNIQUE (user_id, business_id),
    CONSTRAINT chk_membership_role CHECK (role IN ('OWNER', 'ADMIN', 'STAFF'))
);

CREATE INDEX idx_memberships_user ON business_memberships (user_id);
CREATE INDEX idx_memberships_business ON business_memberships (business_id);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    active_business_id UUID,
    family_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    replaced_by_token_hash VARCHAR(64),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE,
    reuse_detected_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_refresh_token_business FOREIGN KEY (active_business_id) REFERENCES businesses (id),
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE categories (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_categories_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT uq_categories_business_name UNIQUE (business_id, name)
);

CREATE INDEX idx_categories_business ON categories (business_id);

CREATE TABLE customers (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    email VARCHAR(255),
    phone VARCHAR(30),
    address VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_customers_business FOREIGN KEY (business_id) REFERENCES businesses (id)
);

CREATE INDEX idx_customers_business ON customers (business_id);

CREATE TABLE products (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    category_id UUID,
    sku VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description VARCHAR(1000),
    unit_price NUMERIC(12, 2) NOT NULL,
    cost_price NUMERIC(12, 2),
    stock_quantity INTEGER NOT NULL DEFAULT 0,
    reorder_level INTEGER NOT NULL DEFAULT 5,
    is_archived BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_products_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories (id),
    CONSTRAINT uq_products_business_sku UNIQUE (business_id, sku),
    CONSTRAINT chk_products_unit_price CHECK (unit_price >= 0),
    CONSTRAINT chk_products_cost_price CHECK (cost_price IS NULL OR cost_price >= 0),
    CONSTRAINT chk_products_stock CHECK (stock_quantity >= 0),
    CONSTRAINT chk_products_reorder CHECK (reorder_level >= 0)
);

CREATE INDEX idx_products_business ON products (business_id);

CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    customer_id UUID,
    created_by_user_id UUID NOT NULL,
    invoice_number VARCHAR(50) NOT NULL,
    subtotal NUMERIC(12, 2) NOT NULL,
    tax_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    discount_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_amount NUMERIC(12, 2) NOT NULL,
    status VARCHAR(20) NOT NULL,
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_invoices_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT fk_invoices_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_invoices_user FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT uq_invoices_business_number UNIQUE (business_id, invoice_number),
    CONSTRAINT chk_invoices_subtotal CHECK (subtotal >= 0),
    CONSTRAINT chk_invoices_tax CHECK (tax_amount >= 0),
    CONSTRAINT chk_invoices_discount CHECK (discount_amount >= 0),
    CONSTRAINT chk_invoices_total CHECK (total_amount >= 0),
    CONSTRAINT chk_invoices_status CHECK (status IN ('DRAFT', 'ISSUED', 'PAID', 'PARTIALLY_PAID', 'VOID'))
);

CREATE INDEX idx_invoices_business_issued ON invoices (business_id, issued_at);

CREATE TABLE invoice_items (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL,
    product_id UUID NOT NULL,
    product_name_snapshot VARCHAR(200) NOT NULL,
    unit_price_snapshot NUMERIC(12, 2) NOT NULL,
    quantity INTEGER NOT NULL,
    line_total NUMERIC(12, 2) NOT NULL,
    CONSTRAINT fk_invoice_items_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT fk_invoice_items_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT chk_invoice_items_price CHECK (unit_price_snapshot >= 0),
    CONSTRAINT chk_invoice_items_qty CHECK (quantity > 0),
    CONSTRAINT chk_invoice_items_total CHECK (line_total >= 0)
);

CREATE INDEX idx_invoice_items_invoice ON invoice_items (invoice_id);

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    invoice_id UUID NOT NULL,
    recorded_by_user_id UUID NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL,
    reference_code VARCHAR(100),
    paid_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_payments_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT fk_payments_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT fk_payments_user FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_payments_amount CHECK (amount > 0),
    CONSTRAINT chk_payments_method CHECK (payment_method IN ('CASH', 'CARD', 'UPI', 'BANK_TRANSFER')),
    CONSTRAINT chk_payments_status CHECK (status IN ('COMPLETED', 'PENDING', 'FAILED', 'REFUNDED'))
);

CREATE INDEX idx_payments_business ON payments (business_id);
CREATE INDEX idx_payments_invoice ON payments (invoice_id);

CREATE TABLE inventory_transactions (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    product_id UUID NOT NULL,
    performed_by_user_id UUID NOT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    quantity_delta INTEGER NOT NULL,
    balance_after INTEGER NOT NULL,
    reference_id UUID,
    note VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_inv_tx_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT fk_inv_tx_product FOREIGN KEY (product_id) REFERENCES products (id),
    CONSTRAINT fk_inv_tx_user FOREIGN KEY (performed_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_inv_tx_type CHECK (transaction_type IN ('INITIAL', 'RESTOCK', 'SALE', 'ADJUSTMENT', 'RETURN')),
    CONSTRAINT chk_inv_tx_balance CHECK (balance_after >= 0)
);

CREATE INDEX idx_inv_tx_business_product ON inventory_transactions (business_id, product_id, created_at);

CREATE TABLE expenses (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL,
    recorded_by_user_id UUID NOT NULL,
    category VARCHAR(100) NOT NULL,
    title VARCHAR(200) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    incurred_on DATE NOT NULL,
    notes VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_expenses_business FOREIGN KEY (business_id) REFERENCES businesses (id),
    CONSTRAINT fk_expenses_user FOREIGN KEY (recorded_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_expenses_amount CHECK (amount >= 0)
);

CREATE INDEX idx_expenses_business_date ON expenses (business_id, incurred_on);
