# QuickBites V3: system walkthrough and recovery runbook

This guide follows one restaurant order through the running application. All HTTP paths below start with `/api/v1` unless noted. Controller and service names are relative to `src/main/java/com/quickbites/`. [Design decisions](DESIGN_DECISIONS.md) explain the alternatives. [Setup](../README.md) lists prerequisites.

## 1. Startup and boundaries

```mermaid
flowchart LR
    caller[Customer / operator / courier] --> limits[Redis request limits]
    limits --> auth[Identity and sessions]
    auth --> web[Feature controllers]
    web --> reads[Catalog, profiles and reporting]
    web --> cart[Cart]
    cart --> catalog[Catalog and identity]
    web --> checkout[Checkout]
    checkout --> cart
    checkout --> pricing[Pricing]
    checkout --> stock[Inventory]
    checkout --> db[(PostgreSQL)]
    db --> relay[Outbox relay]
    relay --> payments[Payment worker]
    payments <--> stripe[Stripe]
    stripe --> hook[Signed webhook]
    hook --> db
    relay --> dispatch[Dispatch]
    relay --> inbox[Inbox and socket hints]
    relay --> mail[Verification mail]
    web --> kitchen[Kitchen]
    web --> delivery[Delivery]
    delivery --> db
    kitchen --> db
```

`QuickBitesApplication` loads the production-named configuration, creates the Hikari pool and lets Flyway apply V1–V5 in order. Migration numbers are schema revisions. Hibernate validates the result. Start with a new database: provisioning V3 on a live V1/V2 schema is not a supported migration. Use a different Redis instance or namespace and signing key per environment. Do not run replicas with different JWT keys, provider namespaces or pricing policies.

Startup checks include JWT key length, paired Stripe credentials, payment window and pricing validation. `AdminInitializer` creates the optional bootstrap account. Start one instance for first bootstrap before scaling out. The management listener defaults to loopback:9091; Compose exposes it internally to Prometheus. Liveness checks process state. Readiness checks Spring availability, PostgreSQL and Redis. Keep public ingress limited to the API port.

## 2. Request and identity flow

1. `RequestLimits` classifies the path and method. For a public request it consumes an IP token. Protected calls consume a second user-scoped token after bearer authentication. Login also checks the username; recovery checks the normalized recipient. The Redis Lua script uses Redis time and stores expiring buckets shared across replicas.
2. `SecurityConfig` verifies signature, issuer, expiry, current user ID, enabled account and active session. It loads current role/permission grants. Role changes take effect on the next HTTP request. `@PreAuthorize` handles actions; owner-scoped queries handle individual records.
3. Spring validates DTOs. MVC and security errors go through `shared/GlobalExceptionHandler`. Expect `application/problem+json` with status, stable `code`, `detail`, `instance`, and `traceId` when present. Field errors contain messages, not rejected values. Server errors include a log lookup `errorId`.
4. Transactional services persist data. Audited JPA entities stamp the actor and timestamps. Business history, security-sensitive operations and external work have separate tables.

### Customers, staff and couriers

```http
POST /api/v1/auth/registrations
Content-Type: application/json

{"userName":"maya","firstName":"Maya","lastName":"Rai","email":"maya@example.org","password":"<private password>"}
```

Registration is always `ROLE_CUSTOMER`. With mail enabled, the transaction inserts `VERIFY` into `outbox`; login is blocked until `POST /auth/email-verifications` receives `{"token":"..."}`. The raw random token is sent via SMTP; PostgreSQL holds a digest for 15 minutes. A repeated request to `POST /auth/password-reset-requests` with `email` sends verification again for an unverified user, or a reset token for a verified user. Unknown emails receive the same 202. `POST /auth/password-resets` with `token` and `password` consumes the code once and revokes all sessions. With mail disabled registration is immediately active and recovery returns 409. Compose routes mail to Mailpit, not a real inbox.

`POST /auth/sessions` takes `username` and `password`. Use `Authorization: Bearer <accessToken>` for authenticated calls. After 15 minutes call `POST /auth/sessions/refresh` with `refreshToken`. Store the new pair atomically; allow one refresh in flight per device. Lost refresh response? Sign in again. Reuse revokes that seven-day session family. Other devices remain independent. `DELETE /auth/sessions/current` logs out one device, `DELETE /auth/sessions` logs out all.

Admins list `/admin/roles`, `/admin/permissions`, `/admin/users` and replace memberships with `PUT /admin/users/{id}/roles` and `{"roleIds":[...]}`. Use returned IDs, not assumed sequence numbers. Assign `ROLE_RESTAURANT_STAFF` to the cook and `ROLE_DELIVERY_AGENT` to the courier. Additional grants need explicit permission checks in code. `PUT /admin/users/{id}/status` with `{"suspended":true}` revokes sessions. `/users/me` reads or replaces profile fields; the account email is immutable. The bootstrap account is protected from deletion, role removal and suspension.

## 3. Exercise an order from an empty database

Use the returned IDs in the following requests. These examples assume the first category, item, variant and address all happen to have ID 1.

| Actor | Request | JSON or outcome |
|---|---|---|
| Admin | `POST /admin/food-categories` | `{"name":"Drinks","active":true}` |
| Admin | `POST /admin/food-items` | `{"name":"Tea","price":80,"active":true,"categoryId":1}` |
| Admin | `POST /admin/food-variants` | `{"foodItemId":1,"name":"Large","price":100}` |
| Admin | `POST /inventory/1/adjustments` | `{"delta":10}` plus a fresh UUID `Idempotency-Key` header |
| Anyone | `GET /catalog/food-items?page=0&size=20` | Also `/catalog/food-categories` and `/catalog/food-variants`; availability is rechecked on purchase. |
| Customer | `POST /customers/me/addresses` | `{"title":"Home","fullAddress":"Milanchowk, Butwal"}`; add both `latitude` and `longitude` for routing |
| Customer | `POST /cart/items` | `{"foodItemId":1,"foodVariantId":1,"quantity":2}` |
| Customer | `POST /orders/quotes` | Returns NPR subtotal 200, fee 20, total 220 and a price `ETag` with the default policy |
| Customer | `POST /orders` | `{"addressId":1,"paymentMethod":"COD"}` plus a new UUID `Idempotency-Key`. Optionally send the price tag in `If-Match`. |
| Customer | `GET /orders/{id}` | Current state, snapshot of items, destination and price. `/status-history` lists transitions. |

GET `/cart` for line IDs. PUT `/cart/items/{id}` replaces quantity (1–10). DELETE that path to remove a line or DELETE `/cart/items` to clear. An add increments an existing quantity; reconcile with GET before retrying an ambiguous add. Stock adjustments are scoped by variant and key; a repeated matching adjustment returns current stock. A different delta on the same key conflicts.

For images, `POST /admin/menu-images` expects a UUID `Idempotency-Key` and multipart `image`. It decodes and re-encodes PNG/JPEG up to 3 MB and four megapixels. Use the returned URL on a catalog write. Set `QB_CLOUDINARY_URL` privately. The upload and catalog edits are separate; review orphaned uploads if the second operation fails. Delete menu children before parents; deactivate variants' parent items instead of deleting referenced stock history.

## 4. Checkout transaction and failure branches

```mermaid
flowchart TD
    input[POST orders with UUID] --> lock[Lock customer row]
    lock --> seen{Existing request?}
    seen -->|same fields| replay[200 original order ID and current state]
    seen -->|changed fields| conflict[409 KEY_REUSED]
    seen -->|new| validate[Validate provider, owned address, cart and variant availability]
    validate --> price[Calculate totals from server prices]
    price --> match{Price precondition matches?}
    match -->|no| stale[412 rollback]
    match -->|yes or omitted| hold[Snapshot order and reserve variants in ascending ID order]
    hold -->|insufficient| rollback[409 rollback restores cart and earlier stock movements]
    hold -->|reserved| commit[Save request, payment, history, outbox, clear cart and commit]
    commit --> cod{Payment method}
    cod -->|COD| kitchen[CONFIRMED]
    cod -->|STRIPE| pending[AWAITING_PAYMENT]
    pending -->|settled on time| kitchen
    pending -->|timeout| restore[EXPIRED and release stock]
    pending -->|cancelled| cancel[CANCELLED and release stock]
    kitchen -->|before preparation| cancel
    restore -->|late success| refund[REFUND_PENDING]
    cancel -->|charged| refund
```

`ordering/Checkout.place` executes the entire local change in one PostgreSQL transaction. Cart mutations use the same customer lock. A failed transaction leaves no completed idempotency record. After a network timeout repeat the exact request with the original key. A 201 includes `Location`; a replay returns 200. Deliberately starting another checkout requires a new key. `If-Match` covers the monetary quote, not the identities of equally priced lines. A 412 requires a new quote and customer approval.

`inventory/Inventory` writes a movement and runs a conditional decrement. An earlier read alone cannot guarantee stock. If two buyers compete for one item, one wins and the failed decrement rolls back the other transaction. Cancellations and expiry use unique compensating `RELEASE` movements. `POST /orders/{id}/cancellations` works only for the owner in `AWAITING_PAYMENT` or `CONFIRMED`. Later cancellations require an operational decision; the public API rejects them.

## 5. Payments: money and kitchen eligibility

COD creates `payment.status=DUE`. The kitchen can start immediately. Stripe requires both `QB_STRIPE_KEY` and `QB_STRIPE_WEBHOOK_SECRET`, plus a distinct stable `QB_PROVIDER_NAMESPACE` for this database and provider account. Use sandbox credentials and the stripe-java 29.5.0 webhook API version. Subscribe to `payment_intent.*` on `/api/v1/webhooks/stripe`. A Stripe-capable client must confirm the PaymentIntent obtained from `GET /orders/{id}/payment` (`clientSecret` appears after the worker succeeds). Keep this response private. Verify NPR support and amount limits for the merchant account before enabling cards.

```mermaid
sequenceDiagram
    participant A as Checkout
    participant D as PostgreSQL
    participant W as Relay / PaymentWorker
    participant S as Stripe
    A->>D: Commit pending order + PAYMENT_CREATE
    W->>D: Claim event lease
    W->>S: Create intent with stable provider key
    W->>D: Bind provider ID and client secret
    S->>A: Signed callback after client confirmation
    A->>D: Unique provider_receipt + PAYMENT_RECONCILE
    W->>S: Fetch authoritative intent
    W->>D: Validate amount, currency and lock order
    alt On time
        W->>D: PAID + CONFIRMED + history + events
    else Late or cancelled
        W->>D: REFUND_PENDING
        W->>S: Request full refund with stable key
        W->>D: REFUNDED, pending or failed
    end
```

Duplicate provider event IDs are ignored. A received callback is a reconciliation signal, never proof of payment. The 30-second sweep expires due orders and rechecks pending payments/refunds after two minutes. Unknown early callbacks are recovered by polling after binding. A successful payment first observed past the deadline is conservatively refunded. Amount/currency mismatch fails the job instead of confirming. A failed refund requires investigation; check the provider before taking manual action. The system does not support split tenders, partial refunds or chargeback accounting.

## 6. Kitchen, courier and customer

1. `GET /staff/orders` returns confirmed, preparing and ready orders. `PATCH /staff/orders/{id}/status` with `{"status":"PREPARING"}` then `{"status":"READY"}`. Invalid transitions fail. A `READY` order emits `DISPATCH`.
2. The courier sets `PUT /delivery-agents/me/availability` to `{"available":true}`. Dispatch locks a role-eligible available courier, preferring the least recently assigned. A partial unique index guarantees at most one unfinished delivery per courier. A missing courier leaves `READY` in a durable queue revisited every ten seconds.
3. Courier `GET /deliveries` shows active assignments. Use the **order ID** as the delivery resource ID. `GET /deliveries/{id}/route` calls OpenRouteService if coordinates and `QB_ORS_KEY` are present. Configure `QB_RESTAURANT_LAT` and `QB_RESTAURANT_LON` for the real origin. Use the textual address if routing is unavailable. The route is informational; the fee is the configured fixed policy.
4. Admin `POST /deliveries/{id}/reassignments` recalls an assignment before pickup and queues it again. After pickup, resolve lost parcels or agent changes with the dispatcher; automatic reassignment would risk duplicate handoff.
5. Courier `POST /deliveries/{id}/pickups` moves to `OUT_FOR_DELIVERY`. `PUT /deliveries/{id}/location` with `latitude` and `longitude` updates the last known position. `GET /orders/{id}/delivery` is scoped to the owner; the customer supplies the private `confirmation` UUID at handoff.
6. Courier `POST /deliveries/{id}/confirmations` with `{"code":"<UUID>","cashReceived":true}` for COD, `false` for a paid card. The same transaction closes the delivery, checks collection, records cash, clears location, advances to `COMPLETED` and releases the agent. Mismatch rolls everything back. Verify current state after a lost response.
7. Admin `GET /admin/reports/orders?from=2026-01-01&until=2026-02-01` groups orders by creation day range (Nepal local time, exclusive end) and current status. Recognized revenue includes only paid, completed orders, including fees. This is an operational cohort report. `/admin/reports/audit?after=0` reads audit entries.

## 7. Events and recovery

`events/Outbox.publish` requires a caller transaction. `Relay` polls every 500 ms, claims up to 32 events sequentially, one at a time, with `SKIP LOCKED`. The claim commits before I/O. A crash makes the work eligible again after 90 seconds. The attempt number fences stale completions. Failures back off exponentially with jitter. After ten failed attempts the event is quarantined. Each kind maps to one consumer; additional effects use separate rows. Do not assume global ordering or exactly-once external delivery.

`ORDER_*` and `AGENT_ASSIGNED` produce durable inbox records unique by event ID. GET `/notifications?after=0`, advance by returned ID and periodically resync from the order resource. Authenticated WebSocket `/api/v1/updates` uses the bearer header on upgrade and emits only `INBOX_CHANGED` on the local node. Use an upgrade client supporting headers; native browser WebSocket clients can poll instead. The inbox remains authoritative if the socket disconnects, a different node handles the event or an invalidation repeats. A delayed event describes history, not necessarily the latest state.

| Symptom | Response and recovery |
| --- | --- |
| 429 | Respect `Retry-After`. Reduce concurrency. Auth, recipient, checkout, read and write budgets differ. |
| Redis unavailable | API reads proceed directly; sensitive writes fail with 503. Logout and signed Stripe callbacks are exempt. Readiness goes down; upstreams respecting it may stop all traffic. Restore Redis, check readiness and retry ambiguous checkout with its original key. |
| Database unavailable or lock timeout | No local commit, or an unknown outcome on connection loss. Check readiness and reconcile the original key after recovery. Never assume an external payment failed based on HTTP timeout. |
| Event backlog | In Grafana inspect oldest age, pending count, failed kind and Hikari pool; search Loki for `event=` and `sourceTrace`. Verify the upstream dependency. GET `/admin/failed-events?after=0`; after fixing the cause POST `/admin/failed-events/{id}/retries`. Inspect payment state and provider references first. |
| Unknown charge or refund | Compare the payment provider ID and order metadata. A dead reconciliation or `REFUND_FAILED` needs manual provider reconciliation. Do not create a replacement charge. Preserve history and audit the resolution. |
| Email timeout | Check SMTP delivery. Only the latest challenge remains valid. Duplicate mail is possible after a lost acknowledgment. Re-request a code after cooldown. |
| Delivery backlog | Inspect `quickbites_dispatch_oldest_seconds`, courier role, availability, active assignments and pickup timestamps. Requeue only pre-pickup orders. |
| Trace or log backend down | Business state remains in PostgreSQL. Expect telemetry gaps; collector retries are bounded. Use application stdout, order history and the audit endpoint. |

## 8. Operations and release checks

Prometheus scrapes `api:9091/actuator/prometheus` every 15 seconds. Grafana shows request rates, p95, resource pressure, event processing and fulfillment. Explore Loki with `{service_name="quickbites"}` and filter by `errorId` or `traceId`. Search Tempo with sampled trace IDs. Worker traces include `event.source_trace` when available. `promtool check config /etc/prometheus/prometheus.yml` inside Prometheus checks syntax. Configure Alertmanager and an actual receiver before relying on paging.

The local Compose stack is a verification environment. Before live traffic use TLS ingress with body limits and trusted client-IP handling, isolated DB/Redis/monitoring networks, secret rotation, tested backup restores and a migration rollback plan. Use least-privilege database roles, production SMTP with TLS, persistent remote telemetry and defined data retention. Rehearse gateway disruption in sandbox, process termination during provider calls, database failover and peak load using realistic stock and order volumes. Use expand/backfill/contract migrations across releases. Do not roll back a schema containing newer payments by deleting data.
