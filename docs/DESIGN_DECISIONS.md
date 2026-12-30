# QuickBites V3: engineering decisions

Use [SYSTEM_FLOW.md](SYSTEM_FLOW.md) to follow a request. This record explains why the boundaries, guarantees and compromises look the way they do. Examples use a single restaurant with one catalog, one stock pool and several concurrent customers, cooks and couriers. V3 is an application revision; API and database versions have separate lifecycles.

## Architecture

### 01 · A modular monolith for a single restaurant

Ten customers can compete for the last meal. A cart service, an inventory service and an ordering service deployed independently would need a distributed agreement about which order owns it. In one JVM with one PostgreSQL database these changes share a commit. An unstructured monolith also permits that commit, but makes it difficult to change the kitchen without touching checkout. Packages group related rules and `ArchitectureTest` verifies their dependency graph with Spring Modulith. A module is a code boundary, not a separate failure domain. Extract a service only when independent scaling, deployment or ownership pays for network failures and data reconciliation.

### 02 · Organize by capability and keep simple features simple

`identity` owns accounts, grants, sessions and addresses. `catalog` owns products and variants; `cart` owns selections. `ordering` owns checkout and the kitchen state machine. `pricing`, `inventory`, `payment`, `delivery`, `routing`, `notification`, `reporting` and `events` separate policies with substantially different dependencies. `shared` contains technical concepts such as errors, paging and audit metadata. Finding all checkout code now starts in `ordering`, rather than tracing package trees organized by Java type. Keep controllers small and move multi-write behavior to transactional services.

### 03 · Enforce the actual dependency graph

Modulith discovers direct subpackages and rejects cycles in tests. ArchUnit alone could encode more detailed rules at the cost of maintaining them. A multi-project Gradle build would enforce compile-time isolation but complicate the ongoing V2 refactor. Current modules are flat: public types at their roots are visible between modules. Some JPA associations and JDBC read models cross boundaries. The test proves acyclicity, not independent database ownership. Move implementation types into `internal` as public interfaces stabilize.

### 04 · Model behavior alongside data

An order is a consistency boundary: it owns immutable line snapshots and legal transitions. `Order.advance` rejects illegal changes regardless of which workflow calls it. The kitchen endpoint separately restricts which transitions a cook can request. Moving both checks to a UI would leave the business rule unenforced on other clients. A simple address edit needs only a validated DTO and owner-scoped service.

### 05 · Apply ports and adapters selectively

`PaymentWorker` depends on `PaymentProvider`; `StripeAdapter` translates provider models, credentials and network failures. A test double can simulate a timeout after Stripe accepted a request. Adding an interface to every stateless mapper would not provide the same benefit. This is dependency inversion at the volatile edge. One responsibility per policy, short contracts and replacing the adapter without changing its caller are the relevant SOLID principles here.

## Persistence and correctness

### 06 · Use PostgreSQL as the authority

Foreign keys, numeric checks, unique constraints, row locks and transactions enforce cross-record invariants. A document database would simplify reading nested menu documents but shift more of the reservation and uniqueness rules into application code. Redis is optimized for expiring counters; it is not the financial ledger. Losing a cache must not lose accepted orders.

### 07 · JPA and parameterized SQL serve different work

JPA fits CRUD and the order/line aggregate. `JdbcTemplate` makes `UPDATE ... WHERE available >= quantity`, `RETURNING`, conditional uniqueness and `SKIP LOCKED` explicit. Both participate in the same Spring transaction with one datasource. Flush new aggregate rows before issuing dependent SQL. Avoid updating a managed entity with raw SQL and then trusting its stale state. jOOQ is worth considering when reporting queries justify generated schema classes. Native SQL makes actual PostgreSQL tests essential.

### 08 · Flyway migrations before Hibernate validation

`ddl-auto=update` cannot describe a safe data backfill or prove which release introduced a constraint. Flyway records ordered SQL and checksums. Liquibase adds richer change-set metadata and portable formats; this app deliberately uses PostgreSQL syntax. Existing V1 and V2 migrations are retained; the new revisions contain accounts, workflow and delivery infrastructure. Add migrations for future changes rather than rewriting an applied revision.

### 09 · Audit fields and historical events have different purposes

`BaseEntity` is a mapped superclass. Spring Data stamps timestamps and actor metadata on JPA writes. `order_history` records the sequence of states; `stock_movement` records deltas; `audit_entry` records selected operator actions. Overwriting `updatedBy` cannot tell who previously collected cash. A full event-sourced model could reconstruct all state but would require replay, projections and event compatibility. Current audit entries are not a tamper-proof compliance ledger. JDBC writes must set their own metadata.

### 10 · Identity and monetary precision

Retain integer/long primary keys for local joins. UUIDs identify client operations, device sessions and one-time delivery confirmations. A UUID never replaces ownership checks. Avoid entity equality on mutable fields or generated keys that change inside a hash collection. NPR amounts use `BigDecimal`, `numeric`, and explicit two-decimal input validation. `movePointRight(2).longValueExact()` converts to provider minor units without floating-point truncation. Name and price snapshots protect historical orders from catalog edits.

### 11 · Place transactions around business changes

At PostgreSQL READ COMMITTED, a prior read does not reserve anything. `Checkout.place` locks the customer, checks prior operations, validates the cart, snapshots prices, reserves inventory and commits the order with its outbox records. A later stock failure also restores the cleared cart. Global SERIALIZABLE isolation would require more transaction retries. Per-repository transactions would leave partial commits. Network I/O occurs outside the checkout transaction; keeping a database connection while waiting on Stripe would exhaust the pool during an outage.

### 12 · Inventory: conditional updates and compensating movements

Two transactions see one portion. Both pass a preliminary availability check. The authoritative SQL condition on the decrement allows only one writer to leave a nonnegative balance. The loser rolls back and receives `409 INSUFFICIENT_STOCK`. A JVM mutex would not coordinate replicas. A Redis lock would require reasoning about lease expiry and a second authority. Reserve variant IDs in sorted order to reduce deadlocks. A unique `(variant_id, operation, reference)` makes release safe to repeat. Each adjustment uses a separate client key; a mismatched delta is rejected.

### 13 · Optimistic and pessimistic concurrency

`@Version` detects an order write made against a stale entity. For competing operations that also have side effects, lock the order before deciding whether to cancel, fulfill or settle. For cart operations, even the first add can lock the stable user row; there may be no cart row yet. Dispatch uses `FOR UPDATE SKIP LOCKED` so two workers can select different available couriers. A partial unique index is the final safeguard against two active deliveries. Locks are short, bounded by database timeouts. A transient contention failure becomes a retryable 503; clients must preserve checkout identity.

## Identity and authorization

### 14 · Signed access tokens plus server-side sessions

Pure self-contained JWTs save a lookup but remain usable until expiry after logout. Opaque sessions achieve immediate revocation but lack a signed identity envelope. V3 verifies the JWT and then checks the session, subject, stable user ID and current authorities against PostgreSQL. This deliberately pays a read cost. It also means the authentication system depends on PostgreSQL. Spring Security performs token verification; the client never supplies trusted authorities.

### 15 · Refresh rotation and account recovery

Refresh credentials are 32 random bytes. Only their SHA-256 digest is stored; unlike passwords these are high-entropy random values, while passwords use BCrypt. `Sessions.rotate` serializes consumption, retains the consumed grant and revokes that family if reused. `noRollbackFor` is intentional: rolling back on a rejected replay would undo revocation. A client racing its own refresh can revoke itself, so serialize refresh requests. Tokens are returned to a bearer client over TLS. Browser cookie authentication would require a different CSRF and cookie design. Recovery codes are single use, short lived and revoke active sessions on password reset.

### 16 · Actor, permission, ownership and state

RBAC groups operational permissions. An agent with a delivery role can only update their own active assignment. A customer who can read orders may not read a neighbor's order. A cook who can change status may not close a delivery. Use 401 for missing/invalid authentication, 403 for denied actions, 404 for missing or unowned personal objects, and 409 for incompatible states. Current grants are evaluated at request time. Account suspension revokes sessions. Adding a custom permission to a role has no effect until an operation checks it.

## HTTP contracts

### 17 · Path versioning

`/api/v1` makes compatibility visible in logs, gateways and OpenAPI. A custom header keeps URLs stable but requires cache and client configuration. Vendor media types allow precise content negotiation but make simple clients harder to operate. Add optional response fields without a new version. Renaming required fields or changing order placement semantics for deployed clients requires a compatibility endpoint or `/api/v2`, a deprecation window and usage measurements. This V3 branch establishes a new contract for a separate deployment. Existing V2 `/auth/login`, `/auth/signup/customer`, `/user/addresses` and `/public/*` clients need adaptation.

### 18 · Nested resources, filters and independent resources

Ask whether the parent defines identity, merely filters a collection, or is part of a business operation. `/customers/me/addresses` derives the owner from authentication. `/orders/{id}/status-history` is meaningful only for that order. `/admin/reports/orders?from=…&until=…` selects a time slice; a nested path per date would make arbitrary intervals cumbersome. `/deliveries` is an independently authorized work queue. Keep navigation shallow. The current catalog exposes flat resource collections referencing parent IDs, avoiding an extra parent lookup for a known variant. If adding cross-category search, use optional query filters instead of multiple competing nested routes.

### 19 · PUT, PATCH and business commands

`PUT /cart/items/{id}` specifies the desired quantity; repeating it should not add another item. `POST /cart/items` increments, so blindly retrying an ambiguous add can overcount. `PATCH /staff/orders/{id}/status` changes one field through a constrained command. A generic order PATCH allowing arbitrary payment fields would bypass lifecycle rules. `POST /orders/{id}/cancellations` models a business request with stock, payment, audit and notification consequences. Checkout returns 201 and `Location`, replay 200, asynchronous acceptance 202 and successful empty operations 204.

### 20 · Bounded lists and price preconditions

Offset pages support back-office page navigation, but concurrent inserts can move results between pages. `Pages.byId` uses a deterministic order and caps pages at 100. The inbox and audit feeds use ID cursors for incremental reads. A database sequence is not a global commit clock; clients should periodically resync current resources. `POST /orders/quotes` returns an ETag representing currency, subtotal and fee. Sending that exact tag as `If-Match` guards the quoted price at checkout. A change returns 412 and rolls back. A durable quote freezing individual line identities would need a different version/resource model.

### 21 · RFC 9457 errors

Spring `ProblemDetail` communicates both HTTP semantics and a stable business code. A client can react to `KEY_REUSED` without parsing human sentences. Custom wrappers for every endpoint obscure standard error tooling. Framework responses preserve headers such as `Allow`; security failures use the same resolver. `errorId` correlates a sanitized 5xx response with logs even when sampling drops a trace. Internal exception messages, SQL, raw provider responses and rejected credentials must not appear in error bodies.

### 22 · Idempotency is scoped to an operation

A phone loses the response after a successful transaction. Repeating the same UUID and request returns the original order's current representation instead of placing a second order. The unique scope is `(user_id, request_key)`; comparison uses address, instructions and payment method. Another customer's key cannot select this order. Storing only an in-memory lock would fail after restart. The key names a checkout attempt, not whatever cart happens to exist later. V3 keeps the mapping as long as the order and uses separate provider idempotency keys.

### 23 · Rate limiting

Fixed windows allow bursts on both sides of a boundary. Sliding logs record each request; a sliding counter approximates them. The Redis token bucket stores balance and refill time, permits a bounded burst, then refills continuously. A single Lua operation uses Redis time and expires idle keys. Defaults are 5 login/auth requests per minute per IP, 5 login attempts per username per minute, 5 registrations per IP per hour, 3 recovery requests per recipient per 15 minutes, 300 reads, 60 writes and 10 checkouts per minute. Authenticated traffic also consumes the corresponding user budget. `Retry-After` is the estimated wait for one token. The effective limit can be lower behind shared NAT. The current connector ignores forwarded headers; configure a trusted proxy boundary before relying on original client IPs.

### 24 · Redis vs local memory

A local bucket is cheap but a user can consume another replica's allowance. Redis provides shared atomic state. A restart can reset budgets. Limit Redis access and memory and monitor command failures. A dependency outage fails closed for login and writes but allows reads, revocation and verified provider callbacks to proceed directly. Readiness intentionally remains conservative.

### 25 · Cache invalidation

V3 does not cache stock, checkout prices or role decisions. Stale cached stock is unacceptable for the final reservation. A public catalog read cache could be justified by load data: key by filter and page, expire with a short TTL, invalidate after the catalog transaction commits and always re-read at checkout. Measure the database bottleneck before adding this second representation.

## Workflow, messaging and provider integration

### 26 · State machine

`OrderStatus.allows` is an explicit transition table expressed as an exhaustive switch. It is easier to test than loosely coordinated flags. A workflow engine becomes attractive for long-running human approvals and many branching timers. Here the database stores deadlines; independent sweeps can resume them after a restart. Payment state is separate because an expired order may still require a refund. Only the allowed actor and state combination can advance the order.

### 27 · Strategies, factories and policy objects

`PaymentPlan.Cash` and `.Card` implement a common initialization contract; `Checkout` builds a map of implementations at injection time. Cash is due on delivery; card checkout requires a provider and a deadline. Adding a new method would also require a migration, settlement and failure tests. `Pricing` is one typed policy shared by previews and checkout. A hierarchy of pricing strategies for a single formula adds no value. A fixed fee keeps checkout independent of route availability. By default it is NPR 20 and is waived strictly above NPR 1,200.

### 28 · Synchronous calls vs events

If a customer can receive success before stock is reserved, overselling is possible. Keep inventory, snapshot, payment initialization and checkout key in the caller transaction. Mail, dispatch and provider calls may wait. The kitchen reads committed order state directly so an outage of the notification worker cannot hide a confirmed order. `Outbox.Consumer` routes one durable message to one responsible handler. Publish separate work for independent effects; no hidden assumption that every consumer receives every message.

### 29 · Transactional outbox vs after-commit listeners

A process can crash after the commit but before a listener runs. The outbox row is part of the business commit. A worker leases it with an atomic update, commits immediately, performs work and conditionally acknowledges the observed attempt. A dead worker loses the lease. A lost acknowledgement repeats the effect, hence unique inbox event IDs, guarded transitions, assignment constraints and stable provider keys. SMTP can still duplicate. Ten failures quarantine a row. Retry with bounded exponential delay and jitter; inspect dependencies and financial state before manual replay. Spring Modulith's event publication registry is an alternative. This implementation uses Modulith for structural verification and explicit SQL for visible leases, administrative replay and backlog inspection.

### 30 · Why not RabbitMQ or Kafka yet?

RabbitMQ supports competing consumers and routing. Kafka fits partitioned replayable streams and independent analytics consumers. Both add infrastructure and still require a reliable database-to-broker handoff. PostgreSQL is already needed here, and row leases fit this workload. The cost is polling, table maintenance and limited throughput. If backlog age increases under normal load, separate workers or add a broker while retaining the outbox. Keep event kinds backward-compatible during rolling deployments.

### 31 · Payments, refunds and reconciliation

The browser redirect is not a receipt. Verify the Stripe signature against the raw payload, deduplicate event IDs, and re-read the bound PaymentIntent. Recheck amount and NPR currency. A paid order is confirmed only before expiry. A late success enters the refund path. Refund creation uses a stable provider key and retrieves known refunds on later checks. Provider key retention is finite: inspect Stripe before replaying old requests. Sweepers recover missing callbacks, and `REFUND_FAILED` requires operator intervention. Never infer final payment failure from a socket timeout.

### 32 · Timeouts, retries and circuit breaking

Timeouts bound one attempt. Backoff spreads retries across time. A circuit breaker rejects calls quickly when a downstream dependency consistently fails. The ORS adapter uses connection/read timeouts and Resilience4j, opening after a 50% failure rate with at least five samples and a 30-second wait. Stripe retries are limited by SDK configuration and the event policy. No external payment call holds the order lock. Keep lease length greater than normal provider timeouts; repeated delivery is still possible.

### 33 · WebSocket, SSE and polling

Polling provides a recovery mechanism at the cost of request volume. SSE works well for one-way data, while WebSocket supports long-lived connections and optional future bidirectional messaging. This implementation uses authenticated native WebSocket upgrade and a content-free invalidation hint. No public STOMP topics contain order data. The database inbox and authenticated GET remain authoritative. Hints are local to the process and are not guaranteed across replicas. Native browser clients cannot set the bearer upgrade header directly; use polling or implement a separate short-lived ticket flow. Never put a long-lived token in a URL.

### 34 · Media storage

Container disks are disposable. A shared object store plus signed URLs offers fine-grained access, while Cloudinary provides managed public menu delivery and image processing. Here only catalog editors upload bounded images, re-encoded from decoded pixels. Deterministic public IDs limit duplicates. Identity documents would require a separate private access and deletion policy; the menu endpoint is unsuitable for them.

### 35 · Routing and dispatch

OpenRouteService avoids the memory, graph import, road restriction and update burden of a local GraphHopper dataset. It introduces network cost and sends coordinates to a provider. Call it only for the assigned agent with a known destination. Use the address during outages. Dispatch prefers least-recently-assigned eligible couriers. Nearest-agent routing would require fresh location data, privacy controls and a travel-time metric; picking the smallest ID would concentrate assignments.

## Operations and verification

### 36 · Structured logs

JSON fields support queries without brittle message parsing. Correlate using `traceId`, `errorId`, `event` and `sourceTrace`. Avoid request bodies, tokens, SMTP credentials, provider secrets and coordinates. Suppress raw Hibernate SQL exception output. Log job failures by class, ID and attempt. Full exception messages may include personal data; collect additional diagnostics in a restricted environment when necessary.

### 37 · OpenTelemetry

Micrometer Observation wraps asynchronous work; the tracing bridge emits OpenTelemetry spans exported through OTLP to the collector and Tempo. HTTP request and worker execution need separate timing. An outbox job may run after the original trace finishes, so it carries source trace identity as a reference rather than a fake synchronous child span. Configure sampling with `QB_TRACE_SAMPLE`. Metrics and operational tables are still required when a trace was not sampled.

### 38 · Prometheus, Grafana and alerts

Prometheus pulls counters, histograms and gauges from Actuator. Grafana combines these with Tempo and Loki. The collector reads structured file logs and exports them via OTLP. Histograms support aggregate latency percentiles. Use bounded tags such as status and event kind; one metric series per customer would exhaust storage. Gauge pending work and oldest age: a worker can have no errors because it has stopped entirely. The dashboard is provisioned from Git. Alert evaluation is included, paging destinations must be configured for the operating team.

### 39 · Liveness vs readiness

Restarting every instance because Redis is down creates a restart storm without repairing Redis. Liveness indicates process health. Readiness includes database and limiter dependencies, so an orchestrator can stop directing new work to unhealthy instances. Payment and mail provider failures are handled separately. The API shuts down gracefully; unfinished leases recover even after abrupt termination.

### 40 · Test the actual failure boundary

`CoreApiTest` runs real migrations, HTTP security, Redis scripts and PostgreSQL concurrency in disposable Testcontainers. A test barrier makes two buyers race. A second test races the same checkout key. Payment tests replace the provider interface, validate a signed fixture, repeat callbacks and simulate a timeout followed by late success. This proves local behavior, not live Stripe configuration. `GlobalExceptionHandlerTest` checks redaction and protocol headers. `ArchitectureTest` checks module topology. The k6 script is a small catalog smoke test, not a checkout throughput benchmark.

### 41 · Configuration and secrets

The production resource allowlist prevents ignored V1 files from entering the JAR. Use validated configuration records for pricing and limits. Externalize credentials; local `.env` is an example workflow, production secrets should come from a managed secret store. A JWT key change invalidates issued tokens. Use a shared key ring and overlap window if deploying live key rotation. Keep the provider namespace stable for retries and distinct between environments.

### 42 · Containerization

Gradle produces a JAR once. Docker copies only that artifact and runs as UID 10001. The Compose bridge keeps PostgreSQL, Redis and management endpoints internal. Host ports bind to loopback. The development stack provides no high availability, external TLS or backup replication. Loki and Tempo storage is local to these verification containers. Do not use it for audit retention.

### 43 · CI and release

The verification workflow runs Gradle tests and builds the image. An automated production rollout needs a registry, secret management, target infrastructure, migration approval and rollback policy. Deploy schema additions before readers that require them, verify readiness and error/latency signals, and delay destructive migrations until all readers have moved. Rolling back the binary is safer than dropping recent orders.

### 44 · Indexes and work queues

Owner-and-ID indexes support scoped histories. Partial indexes restrict scanning to active deliveries, unpaid deadlines and pending events. The cart uses a fetch plan, order items batch-load, and public collection sizes are bounded. Indexes slow writes and need vacuum/statistics maintenance. Use realistic data and `EXPLAIN (ANALYZE, BUFFERS)` on read queries before adding more. Define an archive policy for completed event rows and historical notifications before high-volume operation.

### 45 · Operational reporting vs accounting

Summing all placed orders would treat cancelled and unpaid food as income. Group by the order creation period in Asia/Kathmandu and include only paid, completed totals for the operational revenue view. Separate operational history from provider settlement dates. A financial ledger would also require fees, adjustments, chargebacks, partial refunds, immutable postings and reconciliation with the bank.
