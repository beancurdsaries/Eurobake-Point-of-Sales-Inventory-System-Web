# 0006. Scheduled jobs run on every replica and are safe to overlap

## Context

Two jobs run on a schedule: the nightly expiry sweep in inventory, and the compensation retry in sales. With autoscaling, several replicas run the same job at the same time.

## Decision

Make the jobs safe to overlap instead of electing a leader:

- The expiry sweep locks the expired batches it writes off (`SELECT … FOR UPDATE`). A second replica waits, then finds nothing left to write off.
- The compensation retry calls the idempotent reversal endpoint. A second reversal of the same request changes nothing.
- The sweep also runs at start-up, so stock that expired while the service was down is written off before the first sale.

## Consequences

- No extra infrastructure such as ShedLock tables or a coordination service.
- A little duplicated work at the scheduled minute. If a job ever becomes expensive or non-idempotent, this decision should be revisited.
