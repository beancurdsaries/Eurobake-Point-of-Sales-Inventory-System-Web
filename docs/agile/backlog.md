# Product backlog

Estimates are story points on the Fibonacci scale, agreed in planning poker. Priority follows the order of the epics: the register first, because the bakery cannot open without it.

## Epic A: Sell at the counter

| Id | Story | Points | Sprint | Status |
| --- | --- | --- | --- | --- |
| A1 | As a cashier, I want to find stock by typing part of a product name, so that I can serve the queue quickly. | 3 | 1 | Done |
| A2 | As a cashier, I want the batch that expires first offered first, so that older bread is sold before it goes stale. | 5 | 1 | Done |
| A3 | As a cashier, I want the total and change computed for cash, with an exact-cash button, so that I do not make arithmetic mistakes. | 3 | 1 | Done |
| A4 | As a cashier, I want a checkout that is safe to repeat when the network drops, so that a customer is never charged twice. | 8 | 2 | Done |
| A5 | As a cashier, I want to take card payments and see why a card was declined, so that I can ask for another payment. | 8 | 2 | Done |
| A6 | As a cashier, I want to print a receipt on the counter printer, so that the customer has proof of purchase. | 3 | 2 | Done |
| A7 | As a cashier, I want F2, F4 and F9 shortcuts, so that I can work without the mouse. | 2 | 3 | Done |

Acceptance criteria for **A4**:

- Given a checkout whose response was lost, when the cashier presses Checkout again with the same cart, then the order is not duplicated and stock is deducted once.
- Given a changed cart, when the cashier checks out, then it is treated as a new sale.
- Given inventory is unreachable after stock was deducted, when the sale fails, then the deduction is reversed, now or by the retry job.

Acceptance criteria for **A5**:

- Given test card 4000 0000 0000 0002, when the cashier checks out, then the sale is declined with the reason and no stock is deducted.
- Given an approved card, when the order is saved, then only the brand, last four digits and authorisation code are stored.
- Given a number that fails the Luhn check, then the gateway is never called.

## Epic B: Keep stock right

| Id | Story | Points | Sprint | Status |
| --- | --- | --- | --- | --- |
| B1 | As an administrator, I want to add products with a price and a low-stock level. | 3 | 1 | Done |
| B2 | As a cashier, I want to record a delivery as a batch with its expiry date. | 3 | 1 | Done |
| B3 | As an administrator, I want to see products below their minimum and batches expiring within three days. | 3 | 2 | Done |
| B4 | As an administrator, I want expired stock written off automatically each night, so that it can never be sold. | 5 | 2 | Done |
| B5 | As an administrator, I want every stock change in a ledger with who made it and why, so that I can explain any count. | 5 | 3 | Done |
| B6 | As a cashier, I want to remove damaged items with a reason. | 2 | 3 | Done |

## Epic C: Know how the bakery is doing

| Id | Story | Points | Sprint | Status |
| --- | --- | --- | --- | --- |
| C1 | As an administrator, I want daily sales, average ticket and top products for any date range. | 5 | 3 | Done |
| C2 | As an administrator, I want to export products sold to a spreadsheet. | 2 | 3 | Done |
| C3 | As an administrator, I want to refund a paid order with a reason, returning the items to stock. | 5 | 3 | Done |
| C4 | As an administrator, I want an activity log of sign-ins, stock changes and sales. | 3 | 3 | Done |

## Epic D: Accounts and security

| Id | Story | Points | Sprint | Status |
| --- | --- | --- | --- | --- |
| D1 | As the owner, I want to create the first administrator on a new installation. | 2 | 1 | Done |
| D2 | As an administrator, I want to create, block, unblock and reset cashier accounts. | 3 | 2 | Done |
| D3 | As the owner, I want a cashier blocked after three wrong passwords, but administrators never locked out. | 3 | 1 | Done |
| D4 | As a cashier, I want to change my own password. | 1 | 3 | Done |

## Epic E: Run it reliably

| Id | Story | Points | Sprint | Status |
| --- | --- | --- | --- | --- |
| E1 | As the team, we want every service to run on PostgreSQL, MySQL, SQL Server and Oracle, proven in CI. | 8 | 4 | Done |
| E2 | As the team, we want one command to start the whole system. | 3 | 4 | Done |
| E3 | As the owner, I want dashboards and alerts for failed checkouts and slow pages. | 5 | 4 | Done |
| E4 | As the team, we want the system deployable to Kubernetes with autoscaling at busy hours. | 8 | 4 | Done |
| E5 | As support, I want every error to carry a trace id that finds the request in the logs. | 3 | 4 | Done |

## Next up

| Id | Story | Points |
| --- | --- | --- |
| F1 | As a cashier, I want to scan a barcode to add an item. | 5 |
| F2 | As the owner, I want GCash and Maya QR payments behind the same payment interface. | 8 |
| F3 | As an administrator, I want a partial refund for one line of an order. | 5 |
| F4 | As the owner, I want BIR-compliant official receipt numbering. | 8 |
| F5 | As a cashier, I want the register to keep working offline and sync when the connection returns. | 13 |
