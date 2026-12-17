-- One script for PostgreSQL, MySQL, SQL Server, Oracle and H2 (vendor types come from Flyway placeholders).
CREATE TABLE product (
    id ${id},
    name VARCHAR(160) NOT NULL,
    unit_price DECIMAL(12, 2) NOT NULL,
    critical_level INTEGER DEFAULT 0 NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at ${ts} NOT NULL,
    updated_at ${ts} NOT NULL,
    version ${bigint} DEFAULT 0 NOT NULL,
    CONSTRAINT uq_product_name UNIQUE (name),
    CONSTRAINT ck_product_price CHECK (unit_price > 0),
    CONSTRAINT ck_product_critical CHECK (critical_level >= 0),
    CONSTRAINT ck_product_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
) ${segment};

CREATE TABLE stock_batch (
    id ${id},
    product_id ${bigint} NOT NULL,
    received_on DATE NOT NULL,
    expires_on DATE NOT NULL,
    quantity INTEGER NOT NULL,
    version ${bigint} DEFAULT 0 NOT NULL,
    CONSTRAINT uq_stock_batch UNIQUE (product_id, received_on, expires_on),
    CONSTRAINT fk_stock_batch_product FOREIGN KEY (product_id) REFERENCES product (id),
    CONSTRAINT ck_stock_batch_quantity CHECK (quantity >= 0),
    CONSTRAINT ck_stock_batch_dates CHECK (expires_on > received_on)
) ${segment};

-- Serves the first-expiry-first-out lookups and the expiry sweep.
CREATE INDEX ix_stock_batch_expiry ON stock_batch (expires_on, product_id);

CREATE TABLE stock_movement (
    id ${id},
    product_id ${bigint} NOT NULL,
    batch_id ${bigint} NOT NULL,
    kind VARCHAR(16) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_price DECIMAL(12, 2),
    reference VARCHAR(64),
    actor VARCHAR(64) NOT NULL,
    note VARCHAR(255),
    created_at ${ts} NOT NULL,
    CONSTRAINT fk_movement_product FOREIGN KEY (product_id) REFERENCES product (id),
    CONSTRAINT fk_movement_batch FOREIGN KEY (batch_id) REFERENCES stock_batch (id),
    CONSTRAINT ck_movement_kind CHECK (kind IN ('RECEIVED', 'REMOVED', 'SOLD', 'RETURNED', 'EXPIRED'))
) ${segment};

CREATE INDEX ix_movement_reference ON stock_movement (reference, kind);
CREATE INDEX ix_movement_product_time ON stock_movement (product_id, created_at);
CREATE INDEX ix_movement_time ON stock_movement (created_at);

CREATE TABLE stock_deduction (
    id ${id},
    request_id VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at ${ts} NOT NULL,
    reversed_at ${ts},
    version ${bigint} DEFAULT 0 NOT NULL,
    CONSTRAINT uq_stock_deduction_request UNIQUE (request_id),
    CONSTRAINT ck_stock_deduction_status CHECK (status IN ('APPLIED', 'REVERSED'))
) ${segment};

CREATE TABLE activity_log (
    id ${id},
    actor VARCHAR(64) NOT NULL,
    activity VARCHAR(512) NOT NULL,
    created_at ${ts} NOT NULL
) ${segment};

CREATE INDEX ix_activity_log_created ON activity_log (created_at);
