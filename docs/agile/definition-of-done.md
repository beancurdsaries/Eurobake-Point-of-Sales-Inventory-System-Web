# Definition of Done

A story is done when all of these hold. The pull request template repeats them as a checklist.

## Built

- Acceptance criteria are met and each has at least one automated test.
- Code follows the existing layering: controller, service, repository; no business rules in controllers or Angular templates.
- Money is `BigDecimal` on the server and integer centavos in the browser.
- No secrets, card numbers or personal data in code, logs, fixtures or commits.

## Checked

- `./mvnw verify` passes, including coverage.
- The database matrix in CI passes on PostgreSQL, MySQL, SQL Server and Oracle.
- `yarn format:check`, `yarn test` and `yarn build` pass with no new warnings.
- Another team member reviewed the pull request.

## Shipped

- Database changes are a new Flyway migration, never an edit to a released one.
- API changes are reflected in the OpenAPI annotations and the Angular models.
- Errors reach the user as a sentence they can act on, with a trace id.
- New behaviour is visible in metrics or the activity log where it matters to the owner.
- The README or an ADR is updated when behaviour or architecture changes.
- The product owner accepted it at the sprint review.
