-- One script for PostgreSQL, MySQL, SQL Server, Oracle and H2.
-- ${id}, ${bigint} and ${ts} are Flyway placeholders filled in per vendor (see eurobake-common.yml).
CREATE TABLE employee (
    id ${id},
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    user_role VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    failed_attempts INTEGER DEFAULT 0 NOT NULL,
    last_login_at ${ts},
    created_at ${ts} NOT NULL,
    updated_at ${ts} NOT NULL,
    version ${bigint} DEFAULT 0 NOT NULL,
    CONSTRAINT uq_employee_username UNIQUE (username),
    CONSTRAINT ck_employee_role CHECK (user_role IN ('ADMIN', 'STAFF')),
    CONSTRAINT ck_employee_status CHECK (status IN ('ACTIVE', 'BLOCKED')),
    CONSTRAINT ck_employee_attempts CHECK (failed_attempts >= 0)
);

CREATE TABLE activity_log (
    id ${id},
    actor VARCHAR(64) NOT NULL,
    activity VARCHAR(512) NOT NULL,
    created_at ${ts} NOT NULL
);

CREATE INDEX ix_activity_log_created ON activity_log (created_at);
