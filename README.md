# E-commerce Order Management

A Spring Boot backend for an e-commerce order management system: multi-category catalog,
cart/checkout, inventory tracked and correctly reserved across multiple warehouses, payment
processing (mocked), an order fulfillment lifecycle, an async downstream pipeline (fulfillment
routing, notifications, audit logging), and discounts/tax/returns/refunds. Built for a take-home
assignment with a 48-hour window.

## Tech stack & why

| Choice | Reasoning |
|---|---|
| **Spring Boot 3.3 / Java 21** | The mandated stack; Java 21 is the current LTS. |
| **PostgreSQL** | A real RDBMS with row-level locking is essential to demonstrate correct concurrent inventory reservation - an in-memory DB (H2) doesn't exercise the same concurrency semantics. |
| **Flyway** | Versioned schema migrations instead of Hibernate `ddl-auto` - standard practice, not a CI/CD concern. |
| **Spring Security + HTTP Basic** | Satisfies "basic role-based access control" while deliberately staying off the out-of-scope list (OAuth/SSO/MFA/JWT infrastructure). Simplest thing that demonstrates RBAC correctly and is trivially testable (`curl -u user:pass`). |
| **Testcontainers** | Integration tests run against a real, disposable Postgres rather than mocks or H2 - this is test infrastructure, not the "no containerization" deployment concern the brief excludes. |
| **springdoc-openapi (Swagger UI)** | Makes the API self-explorable for whoever is evaluating this. |
| **Lombok** | Cuts entity/DTO boilerplate. See **Known environment gotcha** below - it has a real interaction with very new JDKs. |

## Architecture

Package-by-feature under `com.example.ecommerce`:

```
user          - User/Role, Spring Security config, admin user provisioning
catalog       - Category, Product, admin CRUD, public browse endpoints
warehouse     - Warehouse, InventoryItem, atomic reservation logic, admin inventory ops
cart          - Cart, CartItem
pricing       - Discount, TaxRule, PricingService (validation, redemption limits, tax calc)
order         - Order, OrderItem, OrderStatusHistory, CheckoutService, async event listener
payment       - Payment, PaymentGateway interface + mock implementation
fulfillment   - Shipment, status-transition validation, order-status aggregation
returns       - ReturnRequest, Refund, approval/rejection workflow
notification  - Notification (logged, not actually sent - see assumptions)
audit         - AuditLog
common        - Shared exceptions, global exception handler, error response shape
config        - Security, async executor, OpenAPI, data seeding
```

Within each feature package, code is further split by layer: `model/` (entities, enums),
`repo/` (Spring Data repositories), `service/` (business logic), `dto/` (request/response
records), `controller/` (`@RestController`s) - not every feature has all five (e.g. `payment`
has no `controller`, since nothing calls it directly over HTTP).

### The core correctness requirement: no oversold inventory

Reservation uses a single atomic conditional `UPDATE` per (product, warehouse) rather than
optimistic-locking retries or explicit `SELECT ... FOR UPDATE`:

```sql
UPDATE inventory_item
SET quantity_reserved = quantity_reserved + :qty
WHERE product_id = :pid AND warehouse_id = :wid
  AND quantity_on_hand - quantity_reserved >= :qty
```

The affected-row-count (0 or 1) tells the caller, atomically, whether that warehouse had enough
stock at that instant - there's no read-then-write gap for a concurrent request to land in. For
each checkout line, `InventoryService` tries warehouses in order of available quantity, splitting
a single line across multiple warehouses if needed, until the full quantity is reserved or it
gives up and throws (rolling back the whole checkout transaction, including any partial
reservations already made in that attempt).

This is proven directly by `InventoryConcurrencyIT`: 30 concurrent checkout attempts against 15
units of stock, asserting exactly 15 succeed and 15 fail cleanly, with no lost updates.

### Order placement (atomic) + downstream pipeline (async, non-blocking)

`CheckoutService.checkout()` is one `@Transactional` method: reserve inventory → price
(discount + tax) → create `Order`/`OrderItem`s/`Payment` → call the mock `PaymentGateway`
synchronously (safe here since it's in-process, not a real network call) → confirm or roll back
+ release reservations on decline. This whole sequence is atomic.

After that transaction *commits*, an `OrderPlacedEvent` fires `@Async` +
`@TransactionalEventListener(phase = AFTER_COMMIT)` listeners that create `Shipment` records
(grouping the warehouse assignments already decided synchronously - this is bookkeeping, not a
routing decision), send a (logged) customer notification, and write an audit log entry. None of
this adds latency to the checkout HTTP response, and it doesn't need a message broker (out of
scope as a distributed system) - Spring's own async eventing is enough at this scale.

### Fulfillment & returns

`Order.status` is derived from its `Shipment`s: an order only reaches PACKED/SHIPPED/DELIVERED
once *every* shipment (one per warehouse involved) has reached that stage, enforced by a strict
next-status-only transition validator. Warehouse staff can only act on shipments/returns for
their own assigned warehouse; admins can act on any. Returning an item restocks inventory and
issues a refund computed proportionally to that line's share of the order's discount and tax.

## Running it

### Prerequisite: use JDK 21 to build, not whatever `java` resolves to

**This bit me during development and will likely bite you too if your machine has a newer JDK
on the default `PATH`.** Lombok's annotation processor (as pinned by Spring Boot 3.3's parent
BOM) silently fails to run under very new JDKs (25+), which manifests as confusing
`cannot find symbol: method getX()` compile errors with no mention of Lombok at all. Point
`JAVA_HOME` at a JDK 21 install before building:

```bash
export JAVA_HOME=/path/to/jdk-21   # e.g. Amazon Corretto 21, Temurin 21, etc.
mvn clean install
```

### Start a database

```bash
docker compose up -d
```

This starts Postgres on **host port 5433** (not 5432) - deliberately avoiding a clash with any
Postgres you may already have running locally on the default port, which is a very common dev
machine conflict.

### Run the app

```bash
mvn spring-boot:run
```

Flyway migrates the schema automatically. A single admin account is seeded on first boot:

- **username:** `admin`
- **password:** `admin123`

(configurable via `app.seed.*` in `application.yml`; disabled entirely in the `test` profile).

Admin, customer, and warehouse-staff accounts are all created the same way after that: `POST
/api/auth/register` for a self-service customer account, or `POST /api/admin/users` (as admin)
for admin/warehouse-staff accounts.

### Explore the API

Swagger UI: http://localhost:8080/swagger-ui.html

All endpoints use HTTP Basic auth (`curl -u username:password ...` or the Swagger "Authorize"
button).

### Run the tests

```bash
mvn test
```

Requires Docker running locally (Testcontainers spins up a real Postgres for the integration
tests - a single container is shared across all IT classes for the whole run). This runs unit
tests (Mockito, no DB) and integration tests (`*IT`, real Postgres + full HTTP/security stack)
together - see **Testing approach** below for why that's non-default Maven behavior.

## Testing approach

- **Unit tests** (`*Test`, Mockito, no Spring context): `InventoryService` reservation math
  including the insufficient-stock and lost-update-race paths, `PricingService` discount
  validation/redemption-limit/tax-proration logic, `ShipmentService` status-transition and
  warehouse-scoping rules, `ReturnService` request/approve/reject and refund computation.
- **Integration tests** (`*IT`, Testcontainers Postgres + MockMvc, full HTTP/security/serialization
  stack): a complete checkout flow including a stock-exceeded rejection, RBAC boundaries
  (unauthenticated/wrong-role/cross-customer-ownership), and a full order lifecycle from
  checkout through async shipment creation (polled with Awaitility, since it's genuinely
  asynchronous) through delivery through return/refund/restock.
- **Concurrency test**: the centerpiece proof for the core requirement - see above.
- Maven's Surefire plugin only picks up `*Test.java` by default; `*IT.java` is conventionally
  Failsafe's job (bound to a separate `verify` phase). To keep this to a single `mvn test`
  command for whoever's evaluating this, `pom.xml` explicitly configures Surefire to include
  both patterns rather than adding a second plugin/lifecycle phase.
- The shared Testcontainers Postgres is a manually-managed static singleton, **not** annotated
  `@Container`/`@Testcontainers` - that combination stops the container after every test class,
  which breaks sharing it across the whole suite. This is Testcontainers' documented "singleton
  container" pattern.

## Assumptions

Documenting every meaningful judgment call, as requested:

- **No inventory hold at cart stage.** Adding to cart only does a soft check against currently
  available stock; the atomic reservation happens at checkout. Holding a reservation for an
  abandoned cart would tie up real stock indefinitely without an expiry mechanism, which felt
  like more complexity than the assignment's scope warranted.
- **Mock payment gateway.** No real PSP integration (out of scope). `MockPaymentGateway` succeeds
  unless the payment method is the sentinel `SIMULATE_FAILURE`, which exists specifically so
  tests can deterministically exercise the decline/rollback path without relying on randomness.
- **Whole-line returns only**, not partial-quantity returns. Adds real complexity for
  comparatively low signal in a time-boxed assignment.
- **Return window**: 30 days from an order's last status update (used as a stand-in for a
  dedicated `deliveredAt` timestamp, since `Order.updatedAt` already changes exactly when it
  transitions to DELIVERED). Configurable via `app.order.return-window-days`.
- **Tax model**: a configurable default rate (`app.order.default-tax-rate`), overridable per
  category via `TaxRule`, or globally via a `TaxRule` with a null category. Discount is prorated
  across lines by subtotal share before each line is taxed.
- **HTTP Basic over JWT/session auth.** Explicitly avoids the "advanced authentication" out-of-scope
  item while still giving real, testable RBAC. No refresh tokens, no logout endpoint (nothing to
  invalidate - each request re-authenticates).
- **Warehouse-staff scoping**: a staff account is tied to exactly one warehouse (`User.warehouseId`)
  and can only act on shipments/returns for that warehouse; admins can act on any.
- **EAGER fetch on a handful of `@ManyToOne` associations** (`Product.category`,
  `Category.parentCategory`, `CartItem.product`, `InventoryItem.product/warehouse`) rather than
  the JPA default of LAZY. Every DTO built from these entities always needs the association, and
  with `open-in-view` disabled (deliberately, to avoid its own well-known problems), lazy access
  from outside the owning transaction throws `LazyInitializationException`. `Order`/`OrderItem`/
  `Shipment`/`ReturnRequest` instead reference each other by plain `Long` id fields rather than
  JPA relations, sidestepping the question entirely for the higher-traffic order path.
- **Product/category deletion is a deactivation**, not a hard delete - orders reference products
  permanently, so removing the row isn't a real option. Categories can be hard-deleted only while
  no product references them.
- **Order cancellation** by the customer is only allowed before anything ships (PLACED/CONFIRMED).
  Once fulfillment has begun, the return flow is the path back.
- **Public catalog browsing** (`GET /api/products`, `GET /api/categories`) is unauthenticated,
  matching how real storefronts work; everything else requires a role.

## AI workflow

Built with Claude Code end-to-end. See `CLAUDE.md` for the project conventions file used during
development, and the recorded video for a walkthrough of the actual session (planning, module-by-
module implementation with a compile-and-test checkpoint after each, a live smoke test that
caught two real bugs - a `LazyInitializationException` and an invalid `@Transactional` on an
`AFTER_COMMIT` listener - before they'd have surfaced in front of an evaluator, and the test
suite).
