# 0001. Three services, split by business capability

## Context

The desktop application is one Swing program over one MySQL schema. Sign-in, stock and sales code read each other's tables directly. The web version should let each part change, scale and fail on its own.

## Decision

Split along the bakery's own lines of work:

- **auth-service** owns employees, credentials, lockout and token issuing.
- **inventory-service** owns products, batches, the stock ledger and expiry.
- **sales-service** owns orders, payments, refunds and reports.

Each has its own database and schema migrations. No service reads another's tables; they talk over HTTP. Shared technical code (errors, security, audit, tracing) lives in the `common` library, which holds no business rules.

## Consequences

- The register's busiest path (stock lookup and checkout) scales without scaling sign-in.
- A sale spans two databases, so it cannot be one ACID transaction: see [0002](0002-checkout-as-an-idempotent-saga.md).
- Reports read only sales data. The order lines copy the product name and price at the time of sale, which is also what a receipt needs.
- Three deployables mean more moving parts locally; Docker Compose and H2 defaults keep that manageable.
