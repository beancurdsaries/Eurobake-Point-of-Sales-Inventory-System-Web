-- One script for PostgreSQL, MySQL, SQL Server, Oracle and H2 (vendor types come from Flyway placeholders).
-- Money is DECIMAL with two decimal places everywhere; nothing is stored as floating point.
CREATE TABLE sales_order (
    id ${id},
    request_id VARCHAR(64) NOT NULL,
    cashier_id ${bigint},
    cashier_username VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    stock_state VARCHAR(16) NOT NULL,
    total DECIMAL(14, 2) DEFAULT 0 NOT NULL,
    item_count INTEGER DEFAULT 0 NOT NULL,
    failure_reason VARCHAR(255),
    created_at ${ts} NOT NULL,
    completed_at ${ts},
    refunded_at ${ts},
    refunded_by VARCHAR(64),
    refund_reason VARCHAR(255),
    version ${bigint} DEFAULT 0 NOT NULL,
    CONSTRAINT uq_sales_order_request UNIQUE (request_id),
    CONSTRAINT ck_sales_order_status CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    CONSTRAINT ck_sales_order_stock CHECK (stock_state IN ('NONE', 'HELD', 'RELEASED', 'RELEASE_PENDING')),
    CONSTRAINT ck_sales_order_total CHECK (total >= 0)
) ${segment};

CREATE INDEX ix_sales_order_created ON sales_order (created_at, status);
CREATE INDEX ix_sales_order_cashier ON sales_order (cashier_username, created_at);
CREATE INDEX ix_sales_order_stock ON sales_order (stock_state);

CREATE TABLE order_line (
    id ${id},
    order_id ${bigint} NOT NULL,
    product_id ${bigint} NOT NULL,
    product_name VARCHAR(160) NOT NULL,
    batch_id ${bigint},
    expires_on DATE,
    quantity INTEGER NOT NULL,
    unit_price DECIMAL(12, 2) NOT NULL,
    line_total DECIMAL(14, 2) NOT NULL,
    CONSTRAINT fk_order_line_order FOREIGN KEY (order_id) REFERENCES sales_order (id),
    CONSTRAINT ck_order_line_quantity CHECK (quantity > 0)
) ${segment};

CREATE INDEX ix_order_line_order ON order_line (order_id);
CREATE INDEX ix_order_line_product ON order_line (product_id);

-- Card numbers and security codes are never stored: brand, last four digits and gateway references only.
CREATE TABLE payment (
    id ${id},
    order_id ${bigint} NOT NULL,
    method VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    amount DECIMAL(14, 2) NOT NULL,
    tendered DECIMAL(14, 2),
    change_due DECIMAL(14, 2),
    card_brand VARCHAR(16),
    card_last4 VARCHAR(4),
    auth_code VARCHAR(16),
    provider_reference VARCHAR(64) NOT NULL,
    created_at ${ts} NOT NULL,
    refunded_at ${ts},
    CONSTRAINT uq_payment_order UNIQUE (order_id),
    CONSTRAINT fk_payment_order FOREIGN KEY (order_id) REFERENCES sales_order (id),
    CONSTRAINT ck_payment_method CHECK (method IN ('CASH', 'CARD')),
    CONSTRAINT ck_payment_status CHECK (status IN ('CAPTURED', 'REFUNDED')),
    CONSTRAINT ck_payment_change CHECK (change_due IS NULL OR change_due >= 0)
) ${segment};

CREATE TABLE activity_log (
    id ${id},
    actor VARCHAR(64) NOT NULL,
    activity VARCHAR(512) NOT NULL,
    created_at ${ts} NOT NULL
) ${segment};

CREATE INDEX ix_activity_log_created ON activity_log (created_at);
