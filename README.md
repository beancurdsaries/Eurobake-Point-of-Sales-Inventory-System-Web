# Eurobake Point of Sales & Inventory System Web

A web version of the Eurobake bakery register and stock system. The original is a Java 8 Swing desktop application on MySQL. This version splits it into three Spring Boot microservices behind an Angular client, and runs on PostgreSQL, MySQL, SQL Server or Oracle.

It keeps what the bakery relies on: first-expiry-first-out batches, low-stock and expiry alerts, cash change, account lockout for cashiers, receipts and sales history. It adds card payments through a simulated gateway, refunds, a stock ledger, reports with CSV export, monitoring, and container and Kubernetes deployment.

## Try it

You need Docker with Compose. From the repository root:

```bash
docker compose up --build
```

The first build takes a few minutes. Then open **http://localhost:8080**. The demo profile seeds 12 products, two weeks of sales history and two accounts:

| Role | Username | Password | Can use |
| --- | --- | --- | --- |
| Administrator | `demo_admin` | `Pandesal!26` | Everything, including reports, accounts, refunds and the activity log |
| Cashier | `demo_cashier` | `Ensaymada!26` | Register, stock lookup, alerts and orders |

These credentials exist only with the `demo` Spring profile. Without it, the first visit asks you to create the administrator.

### A sale to check the arithmetic

1. Sign in as `demo_cashier`. The register opens.
2. Add 3 **Pandesal** and 2 **Banana Loaf**. The total is **₱305.00**.
3. Type `500` as cash received, or press F4 first to jump there. The change is **₱195.00**.
4. Press **Checkout** or F9. The receipt opens and can be printed on 80 mm paper.

To pay by card, choose **Card** and pick a test card from the list under the form. The gateway is simulated and no real network is contacted:

| Card number | Result |
| --- | --- |
| 4242 4242 4242 4242 | Approved (Visa) |
| 5555 5555 5555 4444 | Approved (Mastercard) |
| 4000 0000 0000 0002 | Declined |
| 4000 0000 0000 9995 | Declined: insufficient funds |
| 4000 0000 0000 0119 | Gateway outage (the sale is rolled back and stock is restored) |

Any future expiry date and any three-digit CVC work.

## Architecture

```mermaid
flowchart LR
  browser["Browser<br/>Angular SPA"] -->|"/api/*"| web["web<br/>nginx"]
  web -->|/api/auth| auth["auth-service<br/>:8080"]
  web -->|/api/inventory| inv["inventory-service<br/>:8080"]
  web -->|/api/sales| sales["sales-service<br/>:8080"]
  sales -->|"client credentials<br/>/oauth2/token"| auth
  sales -->|"/internal/deductions<br/>scope inventory.write"| inv
  inv -.->|"JWK Set<br/>/oauth2/jwks"| auth
  sales -.->|JWK Set| auth
  auth --- pg1[("PostgreSQL<br/>eurobake_auth")]
  sales --- pg2[("PostgreSQL<br/>eurobake_sales")]
  inv --- my[("MySQL<br/>eurobake_inventory")]
```

| Service | Owns | Main endpoints |
| --- | --- | --- |
| [auth-service](auth-service) | Employees, sign-in, lockout, tokens | `POST /api/auth/login`, `/api/auth/employees`, `GET /oauth2/jwks`, `POST /oauth2/token` |
| [inventory-service](inventory-service) | Products, batches, stock ledger, expiry | `/api/inventory/products`, `/batches/sellable`, `/alerts`, `/movements`, `/internal/deductions` |
| [sales-service](sales-service) | Orders, payments, refunds, reports | `POST /api/sales/checkout`, `/orders`, `/orders/{id}/refund`, `/reports/summary` |
| [frontend](frontend) | The Angular client and the nginx edge | Everything under `/` |

Each service has its own database and never reads another's tables. The auth service signs RS256 tokens and publishes its public key as a JWK Set; the other services verify tokens with that key, so no secret is shared between them. Service-to-service calls use the OAuth 2 client-credentials grant with a narrow scope. Interactive API documentation is at `/api/<service>/swagger-ui.html` on each service's own port when running locally.

Each service is layered the same way (n-tier): REST controllers and DTOs, then transactional services holding the business rules, then JPA entities and Spring Data repositories. Shared concerns live in [common](common): error handling, security, the audit trail, tracing and configuration.

### How a checkout stays consistent

A sale touches two databases, so it runs as a saga with compensation rather than one distributed transaction:

```mermaid
sequenceDiagram
  participant C as Angular register
  participant S as sales-service
  participant I as inventory-service
  participant G as Card gateway
  C->>S: POST /checkout {requestId, lines, expectedTotal, payment}
  S->>S: Claim requestId as a PENDING order (a repeat returns the first result)
  S->>I: Deduct stock for requestId (idempotent, returns authoritative prices)
  I-->>S: Lines with prices
  S->>S: Compare the total with expectedTotal
  S->>G: Charge (cash: check tender and change)
  alt Paid
    S->>S: Order PAID, payment CAPTURED
    S-->>C: 201 Created with the receipt
  else Declined, price changed or gateway down
    S->>I: Reverse deduction for requestId
    S->>S: Order FAILED
    S-->>C: 402, 409 or 503 problem with a reason and trace id
  end
```

- **Idempotency.** The client sends a UUID per attempt. If the response is lost, pressing Checkout again sends the same id, and the server replies with the original outcome instead of charging twice. Any change to the cart makes a new id.
- **Compensation that cannot be lost.** If the reversal call itself fails, the order is marked `RELEASE_PENDING`, and [CompensationRetryJob](sales-service/src/main/java/com/eurobake/sales/checkout/CompensationRetryJob.java) retries until inventory confirms. A reversal that arrives before its deduction leaves a tombstone, so the late deduction is refused.
- **Prices come from inventory.** The browser's total is only a check. If a price changed since the cart was built, the sale is refused with `PRICE_CHANGED` and nothing is charged.
- **Stock locks** are taken in batch-id order, so two registers selling the same items cannot deadlock.

## Where each skill is shown

| Skill | Where to look |
| --- | --- |
| **Java, Spring Core, Spring Boot** | Java 21 and Spring Boot 3.5 in every service. Constructor injection, `@ConfigurationProperties` records, profiles, scheduling, events, AOP-based transactions and caching. See [PlatformConfig](common/src/main/java/com/eurobake/common/config/PlatformConfig.java) and [AuthProperties](auth-service/src/main/java/com/eurobake/auth/config/AuthProperties.java). |
| **JEE (Jakarta EE) APIs** | Jakarta Persistence, Bean Validation and Servlet APIs throughout, for example the validated records in [EmployeeDtos](auth-service/src/main/java/com/eurobake/auth/employee/EmployeeDtos.java) and the servlet filter [TraceIdResponseFilter](common/src/main/java/com/eurobake/common/web/TraceIdResponseFilter.java). |
| **JPA and Hibernate** | Entities with optimistic locking (`@Version`), pessimistic locks in a deadlock-free order, projections, fetch joins, batch inserts and Flyway migrations. See [StockBatch](inventory-service/src/main/java/com/eurobake/inventory/domain/StockBatch.java), [Repositories](inventory-service/src/main/java/com/eurobake/inventory/domain/Repositories.java) and [SalesRepositories](sales-service/src/main/java/com/eurobake/sales/domain/SalesRepositories.java). |
| **Maven** | Multi-module build with a parent POM, dependency management, a shared test-jar, Surefire for unit tests, Failsafe for database tests, JaCoCo coverage and the Maven Wrapper. See [pom.xml](pom.xml). |
| **HTML5, CSS3** | Semantic markup, native `<dialog>`, CSS grid, custom properties, `@media print` for 80 mm receipts, and reduced-motion support. See [_print.scss](frontend/src/styles/_print.scss). |
| **Angular** | Standalone components, lazy routes, guards, HTTP interceptors, reactive and template forms, RxJS (`switchMap` search, `forkJoin`), signals and `OnPush`. See [app.routes.ts](frontend/src/app/app.routes.ts), [http.ts](frontend/src/app/core/http.ts) and [pos-page.ts](frontend/src/app/features/pos/pos-page.ts). |
| **Full stack** | One feature end to end: the checkout from [cart.ts](frontend/src/app/features/pos/cart.ts) through [CheckoutService](sales-service/src/main/java/com/eurobake/sales/checkout/CheckoutService.java) to [DeductionService](inventory-service/src/main/java/com/eurobake/inventory/service/DeductionService.java) and three databases. |
| **REST APIs** | Resource-oriented URLs, correct status codes (201, 402, 409, 422, 423, 503), RFC 9457 problem details, pagination, `Idempotent-Replayed` header and OpenAPI docs. See [SalesController](sales-service/src/main/java/com/eurobake/sales/api/SalesController.java) and [ApiExceptionHandler](common/src/main/java/com/eurobake/common/error/ApiExceptionHandler.java). |
| **Payment systems and financial transactions** | Payment processors per method, a card gateway port, Luhn check, card data reduced to brand and last four digits, authorisation codes, refunds that restore stock, idempotent charging, `BigDecimal` money in `DECIMAL(14,2)` columns and integer centavos in the browser. See [payment](sales-service/src/main/java/com/eurobake/sales/payment) and [money.ts](frontend/src/app/core/money.ts). |
| **Git** | Small commits that each explain why, a `.gitignore` and `.gitattributes` that keep secrets and line-ending noise out, issue and pull request templates, Dependabot and CI on every push and pull request. See [.github](.github). |
| **MSSQL, MySQL, Oracle, PostgreSQL** | One Flyway script per service runs on all four. Vendor differences are Flyway placeholders in [eurobake-common.yml](common/src/main/resources/eurobake-common.yml). Testcontainers tests boot each service on each database in CI ([DatabaseVendors](common/src/test/java/com/eurobake/common/test/DatabaseVendors.java)). Compose overrides run the stack on SQL Server or Oracle. |
| **OOP and design patterns** | Strategy ([PaymentProcessor](sales-service/src/main/java/com/eurobake/sales/payment/PaymentProcessor.java) with a registry), Ports and Adapters ([CardGateway](sales-service/src/main/java/com/eurobake/sales/payment/CardGateway.java)), Observer ([AuditTrail](common/src/main/java/com/eurobake/common/audit/AuditTrail.java) events written before commit), Saga, Repository, DTO, Facade and rich domain objects that guard their own invariants ([SalesOrder](sales-service/src/main/java/com/eurobake/sales/domain/SalesOrder.java)). |
| **n-tier architecture** | Presentation (Angular, nginx), API (controllers), business (services), persistence (repositories, databases), in each service. |
| **Monitoring, logging, debugging** | Actuator health probes, Prometheus metrics with business counters (`eurobake_checkout_outcomes_total`, `eurobake_payment_amount`), a Micrometer observation around checkout, Grafana dashboard and alert rules, ECS JSON logs, trace ids in every log line, response header and error message, plus an activity log in each service. See [deploy/compose/monitoring.yml](deploy/compose/monitoring.yml). |
| **Performance** | Caffeine caches for alerts and reports (evicted on writes), indexed queries for FEFO lookups, aggregate queries instead of loading entities, JDBC batching, connection pool sizing, HTTP timeouts, lazy-loaded Angular chunks, gzip and immutable caching at nginx, and autoscaling in Kubernetes. |
| **TypeScript, npm, Yarn** | Strict TypeScript with strict templates. Yarn 1 with a committed lockfile; scripts in [package.json](frontend/package.json). |
| **Gulp** | [gulpfile.mjs](frontend/gulpfile.mjs) stamps each build and compiles the nginx maintenance page from the app's own SASS tokens. It runs before `yarn build`. |
| **SASS** | Design tokens as maps, functions and mixins, generated button variants, and shared component classes. See [frontend/src/styles](frontend/src/styles). |
| **Agile** | Product backlog with user stories, acceptance criteria and estimates, a sprint plan with review demos, a Definition of Done, and issue and pull request templates. See [docs/agile](docs/agile). |
| **Microservices** | Three independently deployable services with their own data, token-based trust, client-credentials calls, a saga, health checks and graceful shutdown. |
| **Docker** | One multi-stage, layered, non-root [Dockerfile](Dockerfile) for the services; a separate one for the [web tier](frontend/Dockerfile); [docker-compose.yml](docker-compose.yml) with health-gated start-up. |
| **Kubernetes** | Kustomize base and production overlay: Deployments with probes, Services, Ingress, HPA, PDBs, NetworkPolicies, StatefulSets with volumes, generated ConfigMaps and Secrets, and the restricted Pod Security standard. See [deploy/k8s](deploy/k8s). |

### A note on Angular versions

The client uses Angular 22, the current release. Angular 6 code (NgModules, `HttpClient`, interceptors, guards, reactive forms, RxJS pipelines) is still the foundation of what is here, and those parts are written in that style. The newer pieces are standalone components instead of NgModules, signals alongside RxJS, the `@if` and `@for` control flow, and functional guards and interceptors. The same structure would compile on Angular 6 with NgModules and class-based guards.

## Run without Docker

You need JDK 21 and Node 24 with Yarn 1. Each service starts on an in-memory H2 database with demo data, so no database server is needed:

```bash
./mvnw -pl auth-service -am spring-boot:run        # http://localhost:8081
./mvnw -pl inventory-service -am spring-boot:run   # http://localhost:8082
./mvnw -pl sales-service -am spring-boot:run       # http://localhost:8083
cd frontend && yarn install && yarn start          # http://localhost:4200
```

Run each in its own terminal. On Windows use `mvnw.cmd`. To use a real database, set `SPRING_PROFILES_ACTIVE` to `postgres`, `mysql`, `mssql` or `oracle` (add `,demo` for sample data) and set `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` and `DB_PASSWORD`.

## Tests

```bash
./mvnw verify                                           # unit and Spring slice tests, H2, with coverage
./mvnw verify -Pcontainers -Dit.vendor=postgres         # also mysql, mssql or oracle; needs Docker
node scripts/smoke-test.mjs                             # end to end against a running stack (docker compose up)
cd frontend && yarn test                                # Vitest specs
```

The backend tests cover sign-in and lockout, token validation, FEFO selection, expiry write-offs, the stock ledger, every checkout path (paid, declined, insufficient cash, price changed, inventory down, replayed requests, compensation retries), refunds and card number checks. CI runs the database tests on all four vendors. The smoke test signs in through nginx, makes cash and card sales, checks replays, declines, stale prices, refunds and stock levels, and confirms the edge hides internal endpoints.

## Monitoring

```bash
docker compose -f docker-compose.yml -f deploy/compose/monitoring.yml up --build
```

Prometheus is at http://localhost:9090 and Grafana at http://localhost:3000, which opens the Eurobake dashboard with checkouts, takings, failure ratio, latency, errors, heap and connection pool use. Every API error carries a `traceId`, which also appears on the cashier's screen, in the `X-Trace-Id` response header and in each JSON log line, so one id finds the whole request across services:

```bash
docker compose logs sales-service inventory-service | grep <traceId>
```

## Other databases

```bash
docker compose -f docker-compose.yml -f deploy/compose/mssql.yml up --build    # sales on SQL Server 2022
docker compose -f docker-compose.yml -f deploy/compose/oracle.yml up --build   # inventory on Oracle 23ai Free
```

The SQL Server override accepts the SQL Server Developer Edition licence when it runs.

## Kubernetes

```bash
sh deploy/k8s/generate-secrets.sh        # writes deploy/k8s/base/secrets.env (git-ignored)
kubectl apply -k deploy/k8s/base         # demo data, local images
kubectl apply -k deploy/k8s/overlays/production
```

The base expects images tagged `eurobake/<name>:local` (build them with `docker compose build`) and an nginx ingress controller. It serves `eurobake.localtest.me`, which resolves to 127.0.0.1. The production overlay switches to published images, drops demo data, adds replicas and TLS.

## Configuration

| Variable | Used by | Default |
| --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | all services | `h2,demo` |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | all services | per vendor profile |
| `JWT_PRIVATE_KEY` | auth | none: a temporary key is generated, and tokens end on restart |
| `SALES_CLIENT_SECRET` | auth, sales | a local-only value; always set it outside development |
| `AUTH_JWKS_URI`, `JWT_ISSUER` | inventory, sales | `http://localhost:8081/oauth2/jwks`, `eurobake-auth` |
| `AUTH_URL`, `INVENTORY_URL` | sales | `http://localhost:8081`, `http://localhost:8082` |
| `TOKEN_TTL` | auth | `8h`, one shift |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | all services | plain text locally; `ecs` in containers |

Compose reads overrides from a `.env` file; see [.env.example](.env.example).

## Security notes

- Passwords are hashed with PBKDF2-HMAC-SHA256 at 600,000 iterations, and older hashes are upgraded at the next sign-in. Cashiers are blocked after three wrong passwords; administrators are never locked out, so the bakery cannot lose access.
- Card numbers and CVCs are never stored or logged. Orders keep the brand, last four digits and authorisation code.
- The edge exposes only `/api/*`. Internal deduction endpoints, the token endpoint and actuator are reachable only inside the network.
- Containers run as non-root users with read-only file systems in Kubernetes.
- The simulated gateway is for demonstration. A real deployment would put a PCI DSS compliant provider behind the same `CardGateway` interface and tokenise cards in the browser.

## Project layout

```
common/              shared library: errors, security, audit, tracing, config, test support
auth-service/        employees, sign-in, tokens
inventory-service/   products, batches, ledger, deductions
sales-service/       checkout saga, payments, orders, reports
frontend/            Angular client, SASS, Gulp, nginx
deploy/              Compose overrides, Prometheus, Grafana, PostgreSQL init, Kubernetes
docs/                architecture decisions and Agile artefacts
```

## Background

This project started from the [Eurobake desktop application](https://github.com/beancurdsaries/EurobakePOSIS_beta042). The bakery rules carry over: the FEFO batch choice, the expiry date as the first day a batch cannot be sold, the three-strike cashier lockout, the exact-cash button, and the F2 and F4 shortcuts. See [docs/adr](docs/adr) for why the web version is built the way it is.
