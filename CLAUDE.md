# CLAUDE.md

Project conventions for Claude Code (or any future contributor) working in this repository.

## What this is

Spring Boot backend for an e-commerce order management system - catalog, cart/checkout,
multi-warehouse inventory with correct concurrent reservation, payments (mocked), fulfillment
lifecycle, async downstream pipeline, discounts/tax/returns/refunds. Full context and reasoning
is in `README.md` - read that first for the "why," not just the "what."

## Build & run

**Always build with JDK 21, not whatever `java` resolves to on this machine.** Lombok's
annotation processor (as pinned by the Spring Boot 3.3 parent BOM) silently no-ops under newer
JDKs (25+) instead of erroring clearly - it manifests as `cannot find symbol: method getX()`
compile errors that look unrelated to Lombok entirely. Check available JDKs with
`/usr/libexec/java_home -V` (macOS) and set `JAVA_HOME` explicitly:

```bash
export JAVA_HOME=/path/to/jdk-21
mvn clean install
```

```bash
docker compose up -d          # dev Postgres on host port 5433 (not 5432 - avoids local-Postgres clashes)
mvn spring-boot:run            # Flyway migrates automatically; seeded admin: admin / admin123
mvn test                       # unit + integration (needs Docker running - Testcontainers)
```

If Testcontainers fails with `BadRequestException ... FATAL` or a Docker API version mismatch
against a very new Docker Desktop, a `src/test/resources/docker-java.properties` with
`api.version=1.44` is already in place to pin it - see that file's comment if it needs bumping
further for a newer Docker release.

## Architecture

Package-by-feature under `com.example.ecommerce`: `user`, `catalog`, `warehouse`, `cart`,
`pricing`, `order`, `payment`, `fulfillment`, `returns`, `notification`, `audit`, `common`,
`config`. Within each feature package, layers are further split into subpackages:

```
<feature>/
  model/       - JPA entities and enums
  repo/        - Spring Data repositories
  service/     - business logic, @Transactional boundaries
  dto/         - request/response records
  controller/  - @RestControllers
```

Not every feature has all five - e.g. `payment` and `notification` have no `controller`/`dto`
since nothing calls them directly over HTTP; `order` additionally has an `event/` subpackage for
`OrderPlacedEvent` and its listener, which doesn't fit the five-layer split cleanly. When adding
a new class, put it in the matching subpackage of its feature rather than at the feature
package's root.

Cross-references between aggregates (e.g. `OrderItem` → warehouse, `Cart` → customer) mostly use
plain `Long` id fields rather than JPA `@ManyToOne` relations, specifically to avoid needing
those entities loaded/joined together and to sidestep lazy-loading-outside-the-transaction
issues on the highest-traffic paths (order, fulfillment, returns). The catalog/cart/inventory
side does use real `@ManyToOne` relations where the association is genuinely always needed
downstream - see those fields' EAGER-fetch comments for why.

## Conventions

- **DTOs are Java records** with a static `from(Entity)` factory method; request DTOs carry Bean
  Validation annotations (`@NotBlank`, `@Min`, etc.) and are always bound via `@Valid @RequestBody`.
- **Domain exceptions extend `ApiException`** (`common/exception/`), each carrying its own
  `HttpStatus`; `GlobalExceptionHandler` is the only place that translates exceptions to HTTP
  responses. Add a new exception type there rather than reaching for a generic
  `ResponseStatusException` inline in a controller.
- **Services own transactions** (`@Transactional` at the service-method level, not on
  controllers). Controllers stay thin: bind the DTO, call one service method, map the result.
- **Entities use Lombok** (`@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder`) -
  keep that annotation set consistent on new entities rather than hand-writing accessors.
- **Ownership checks live in the service layer**, not just role checks in `SecurityConfig` -
  e.g. a customer's order-detail endpoint is role-gated to CUSTOMER *and* the service verifies
  `order.customerId` matches the authenticated principal before returning it.
- **Money is `BigDecimal`** everywhere, scale 2, `RoundingMode.HALF_UP` at the point a value is
  finalized (never mid-computation).

## Testing

- Unit tests (`*Test`, Mockito, no Spring context) for service-layer logic - this is where most
  edge-case coverage should go, since it's fast and doesn't need Docker.
- Integration tests (`*IT`, real Postgres via Testcontainers + MockMvc through the full HTTP/
  security stack) for flows that need to prove the wiring actually works end-to-end - checkout,
  RBAC boundaries, the full order→fulfillment→return lifecycle.
- `AbstractIntegrationTest` manages the shared Postgres container as a manually-started static
  singleton, deliberately **not** annotated `@Container`/`@Testcontainers` - that combination
  stops the container after every test class, breaking sharing across the suite. Don't add those
  annotations back without re-verifying the whole suite still passes together (not just each
  class run in isolation - that's exactly how this bug hid the first time).
- `pom.xml`'s Surefire config explicitly includes `**/*IT.java` alongside `**/*Test.java` so a
  plain `mvn test` runs everything; don't assume Surefire's defaults cover integration tests.
- When adding a new async/event-driven side effect, remember `@TransactionalEventListener`
  methods must not carry a plain `@Transactional` (Spring rejects `REQUIRED` there since there's
  no transaction left to join after commit) - use `REQUIRES_NEW` if the listener itself needs a
  transaction.

## Skills used during development

- Plan-mode workflow: explored the (empty) requirement, designed the domain model and the
  concurrency/async approach, wrote a plan file, got it approved, then implemented module by
  module with a compile check after each and a git commit per module.
- No custom project skills were defined for this repo; standard Claude Code tool use (Read,
  Write, Edit, Bash, TaskCreate/TaskUpdate for progress tracking) throughout.
