## What and why

<!-- The story or bug this closes, and the approach in a sentence or two. -->
Closes #

## Definition of Done

- [ ] Acceptance criteria are covered by tests (unit, slice or integration)
- [ ] `./mvnw verify` and `yarn test` pass locally; CI is green, including the database matrix
- [ ] API changes are reflected in the OpenAPI annotations and the Angular models
- [ ] Database changes are a new Flyway migration that runs on all four vendors (never an edited one)
- [ ] Money stays in `BigDecimal` on the server and centavos on the client
- [ ] No secrets, card numbers or personal data in code, logs or fixtures
- [ ] README or an ADR updated if behaviour or architecture changed

## How it was checked

<!-- Commands run, screens tried, screenshots for UI changes. -->
