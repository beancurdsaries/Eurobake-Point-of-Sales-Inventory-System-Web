#!/bin/sh
# One PostgreSQL server, one database and owner per service: services never share tables.
set -eu
psql -v ON_ERROR_STOP=1 --username postgres <<SQL
CREATE ROLE auth LOGIN PASSWORD '${AUTH_DB_PASSWORD}';
CREATE DATABASE eurobake_auth OWNER auth;
CREATE ROLE sales LOGIN PASSWORD '${SALES_DB_PASSWORD}';
CREATE DATABASE eurobake_sales OWNER sales;
SQL
