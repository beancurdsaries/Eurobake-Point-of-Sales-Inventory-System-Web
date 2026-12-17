# Architecture decisions

Each record states one decision, the reasons for it and what it costs. New decisions get the next number; a decision that changes is superseded by a new record, not edited.

| # | Decision | Status |
| --- | --- | --- |
| [0001](0001-three-services-by-business-capability.md) | Three services, split by business capability | Accepted |
| [0002](0002-checkout-as-an-idempotent-saga.md) | Checkout is an idempotent saga with compensation | Accepted |
| [0003](0003-one-migration-four-databases.md) | One migration script per service for four databases | Accepted |
| [0004](0004-rs256-tokens-and-client-credentials.md) | RS256 tokens published as a JWK Set; client credentials between services | Accepted |
| [0005](0005-money-in-decimal-and-centavos.md) | Money is `BigDecimal` on the server and integer centavos in the browser | Accepted |
| [0006](0006-scheduled-jobs-on-every-replica.md) | Scheduled jobs run on every replica and are safe to overlap | Accepted |
