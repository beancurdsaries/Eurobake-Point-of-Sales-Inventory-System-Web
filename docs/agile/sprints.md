# Sprint plan

The backlog is cut into four two-week increments. Each one ends with something the bakery could use, and a review demo that runs on the demo data.

| Sprint | Goal | Stories | Points |
| --- | --- | --- | --- |
| 1 | A cashier can sign in and make a cash sale from FEFO stock | A1, A2, A3, B1, B2, D1, D3 | 22 |
| 2 | Sales are safe to retry, and cards work end to end | A4, A5, A6, B3, B4, D2 | 30 |
| 3 | The owner can see, explain and correct the numbers | A7, B5, B6, C1, C2, C3, C4, D4 | 25 |
| 4 | It runs anywhere and says when it is unhealthy | E1, E2, E3, E4, E5 | 27 |

## Review demos

Each review shows the sprint goal working, not slides.

1. **Cash sale.** Sign in as `demo_cashier`, sell 3 Pandesal and 2 Banana Loaf for ₱305.00, take ₱500 and give ₱195.00 change. Show that the batch expiring first was used. Enter three wrong passwords for a cashier and show the account blocked.
2. **Safe retries and cards.** Approve a Visa test card, decline 4000 0000 0000 0002, then stop the inventory service during a sale and show that nothing is charged and the stock comes back when it restarts. Print a receipt.
3. **Numbers the owner trusts.** Refund an order and follow the units back into the stock ledger. Show the reports for the last 7 days and open the CSV in a spreadsheet. Show the activity log.
4. **Operations.** Start the stack on SQL Server and Oracle with the Compose overrides. Open the Grafana dashboard during a few sales. Copy a trace id from an error on the register and find the request in the logs.

## Risks to watch

| Risk | Mitigation |
| --- | --- |
| A sale spans two databases | Saga with idempotent steps and a retry job ([ADR 0002](../adr/0002-checkout-as-an-idempotent-saga.md)) |
| Four database vendors drift apart | One migration per service, vendor tests in CI on every pull request ([ADR 0003](../adr/0003-one-migration-four-databases.md)) |
| Card data handling | Never store the number or CVC; simulated gateway behind an interface a certified provider can replace |
