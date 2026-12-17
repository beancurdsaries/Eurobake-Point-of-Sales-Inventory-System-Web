# 0005. Money is BigDecimal on the server and integer centavos in the browser

## Context

Binary floating point cannot represent most peso amounts: `0.1 + 0.2` is not `0.3`. A register that is off by a centavo loses the cashier's trust.

## Decision

- Server: `BigDecimal` with scale 2, stored as `DECIMAL(14,2)`. Prices with more than two decimals are rejected (`RoundingMode.UNNECESSARY`) rather than silently rounded; line totals are exact products; the one division, the average ticket in reports, rounds half up. Totals are computed from quantities and unit prices, never accepted from the client.
- Browser: amounts are converted to integer centavos on arrival (`toCentavos`), all arithmetic is in integers, and amounts are converted back only for display and for the API.
- JSON carries amounts as numbers with two decimals.

## Consequences

- Totals and change are exact on both sides, and the client's `expectedTotal` check compares like with like.
- Every money field needs the conversion at the boundary; the `Centavos` type alias and `money.spec.ts` make mistakes visible.
