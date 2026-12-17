# 0002. Checkout is an idempotent saga with compensation

## Context

A checkout deducts stock (inventory database), takes payment (gateway) and records the order (sales database). Networks drop responses, so the register may not know whether a sale went through. The desktop version answered this with a unique checkout request id, and asked the cashier to retry with the same cart.

## Decision

- The client sends a `requestId` (UUID) with each attempt. The sales service first claims it as a `PENDING` order. A unique constraint makes a second claim fail, and the second request then gets the first one's outcome.
- Inventory deductions are keyed by the same id and are idempotent. Inventory returns the authoritative prices, and the sale stops if the total differs from what the cashier saw.
- Payment comes last, after stock is held. If payment fails, or anything after the deduction fails, the deduction is reversed.
- A reversal that cannot reach inventory leaves the order `RELEASE_PENDING`; a scheduled job retries it. A reversal that arrives before its deduction writes a tombstone, so the late deduction is refused.
- The client keeps the request id only when it received no response; any definitive answer or cart change makes a new id.

## Consequences

- No double charges and no lost stock, without distributed transactions.
- For a short time, stock can be held for a sale that will fail. FEFO lookups simply see slightly less stock.
- Every new step in checkout needs its compensation written and tested; `CheckoutSagaTest` covers each failure point.
