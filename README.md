# Temporal Saga Orchestration Demo — Spring Boot Edition

An order-processing saga orchestrated by **Temporal**, built as a Maven
multi-module Spring Boot project, now with:

- **Keycloak-secured API gateway**, with Swagger UI wired to Keycloak's
  token endpoint so you can log in and call the API from one browser tab.
- **Inventory / Payment / Shipping** rewritten as **Spring Boot + Vert.x**,
  each backed by its own **Postgres** database, each running **50 Vert.x
  worker verticle instances** sharing one HTTP port for concurrency.
- A **circuit breaker** (Resilience4j) around every outbound call the
  orchestrator makes to those services — a tripped breaker fails the
  activity exactly like a genuine downstream failure would, which drives
  the saga's `compensate()` path the same way any other failure does.

## Architecture

```
        Browser / curl
             │  Bearer token from Keycloak
             ▼
   ┌───────────────────┐        ┌───────────────┐
   │    api-gateway       │───────▶│   Keycloak      │  (JWT issuer, token endpoint,
   │  (Spring Boot, secured│        │  saga-realm     │   Swagger UI "Authorize" button)
   │  by Keycloak JWT)      │        └───────────────┘
   └─────────┬─────────┘
             │ starts/queries workflow
             ▼
   ┌───────────────────┐
   │  temporal-worker      │  OrderSagaWorkflow + Saga compensation
   │  (Spring Boot)         │  each activity call wrapped in a
   └─────────┬─────────┘  Resilience4j CircuitBreaker
     1. reserve │ 2. charge │ 3. ship
        ▼       ▼       ▼
 ┌───────────┐ ┌───────────┐ ┌───────────┐
 │ inventory-  │ │ payment-   │ │ shipping-  │   Spring Boot + Vert.x,
 │ service     │ │ service    │ │ service    │   50 worker verticles each,
 │ (Vert.x)    │ │ (Vert.x)   │ │ (Vert.x)   │   own Postgres DB each
 └─────┬─────┘ └─────┬─────┘ └─────┬─────┘
       ▼             ▼             ▼
 inventory_db    payment_db    shipping_db      (all on one saga-postgres server)
```

## Project layout (Maven multi-module reactor)

```
temporal-saga-springboot/
├── pom.xml                         # ROOT parent POM — shared versions (Spring Boot BOM,
│                                    #   Vert.x, Resilience4j, springdoc)
├── docker-compose.yml
├── keycloak/realm-export.json      # Pre-built realm: client + demo user, auto-imported
├── postgres-init/init-databases.sql# Creates inventory_db / payment_db / shipping_db
├── temporal-worker/                # Child of root — the saga orchestrator
│   └── src/main/java/com/example/saga/
│       ├── workflow/OrderSagaWorkflowImpl.java   # Saga logic (unchanged from before)
│       ├── activities/OrderActivitiesImpl.java    # Now wraps calls in a CircuitBreaker
│       └── config/CircuitBreakerConfig.java        # Registers the 3 breakers
├── api-gateway/                    # Child of root — secured REST entrypoint
│   └── src/main/java/com/example/gateway/
│       ├── security/SecurityConfig.java             # JWT resource-server config
│       ├── config/OpenApiConfig.java                # Wires Keycloak token endpoint into Swagger UI
│       └── controller/OrderController.java
└── services/                       # Child of root — aggregator (packaging=pom)
    ├── inventory-service/          #   Grandchild — Spring Boot + Vert.x + Postgres
    ├── payment-service/            #   Grandchild — Spring Boot + Vert.x + Postgres
    └── shipping-service/           #   Grandchild — Spring Boot + Vert.x + Postgres
```

## Running it

```bash
docker compose up --build
```

First build pulls a lot (Maven Central + Keycloak + Postgres images), so
give it a few minutes. Once everything's up:

| Service            | URL                                   |
|---------------------|----------------------------------------|
| Temporal Web UI     | http://localhost:8080                  |
| Keycloak admin      | http://localhost:8081 (admin/admin)    |
| API gateway         | http://localhost:3000                  |
| **Swagger UI**       | **http://localhost:3000/swagger-ui.html** |
| inventory-service   | http://localhost:3002                  |
| payment-service     | http://localhost:3001                  |
| shipping-service    | http://localhost:3003                  |
| saga-postgres        | localhost:5433 (user/pass: saga/saga)  |

### 1. Get a token and call the API from Swagger UI

Open **http://localhost:3000/swagger-ui.html**, click **Authorize**, pick
the `password` flow, and log in with:

```
client_id:     gateway-client
client_secret: gateway-secret
username:      demo
password:      demo123
```

Swagger UI fetches a real access token from Keycloak's token endpoint
(`http://localhost:8081/realms/saga-realm/protocol/openid-connect/token`)
and attaches it to every "Try it out" call automatically — expand
`POST /orders`, click **Try it out**, and send a request.

### ...or get a token with curl

```bash
TOKEN=$(curl -s -X POST \
  http://localhost:8081/realms/saga-realm/protocol/openid-connect/token \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=password" \
  -d "client_id=gateway-client" \
  -d "client_secret=gateway-secret" \
  -d "username=demo" \
  -d "password=demo123" | python3 -c "import sys,json; print(json.load(sys.stdin)['access_token'])")

curl -X POST http://localhost:3000/orders \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"items":[{"sku":"WIDGET-1","qty":2}],"amount":59.99,"shippingAddress":"42 Wallaby Way"}'
```

Calling `/orders` **without** a token now returns `401 Unauthorized` —
only `/health`, `/swagger-ui/**`, and `/v3/api-docs/**` are open.

### 2. Trigger compensation

Same as before — set `failShipping`, `failPayment`, or `failInventory` to
`true` in the request body, and watch the earlier steps get rolled back
via `/refund` and `/release` on the other services (now persisted rows
actually getting deleted from `payment_db`/`inventory_db`, not just an
in-memory map).

### 3. Trip the circuit breaker

Each downstream call goes through a per-service `CircuitBreaker`
(sliding window of the last 10 calls, trips at a 50% failure rate once at
least 5 calls have been observed, stays OPEN for 10s before probing again
— see `CircuitBreakerConfig.java`). To see it trip, fire several
`failPayment: true` orders back-to-back:

```bash
for i in $(seq 1 6); do
  curl -s -X POST http://localhost:3000/orders \
    -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
    -d '{"amount": 10, "failPayment": true}' | python3 -m json.tool
done
```

Watch the `temporal-worker` logs: after enough failures, you'll see
`processPayment blocked or failed via circuit breaker [OPEN]` instead of
an actual HTTP call being attempted — the breaker is now short-circuiting
requests to a service it's decided is unhealthy. The activity still fails
either way, Temporal still retries per its `RetryOptions`, and once
retries are exhausted `OrderSagaWorkflowImpl` still calls
`saga.compensate()` exactly as before — the breaker changes *how fast* a
struggling service fails, not *what happens* when it does.

## The three big additions, in more detail

### Keycloak + Swagger UI token endpoint

- `SecurityConfig` turns `api-gateway` into an OAuth2 Resource Server:
  every `/orders/**` request needs a valid Bearer JWT.
- Signature/expiry validation uses `jwk-set-uri` (not `issuer-uri`) —
  deliberately, because the gateway container reaches Keycloak as
  `keycloak:8080` on the Docker network while tokens are issued for
  callers hitting `localhost:8081`, so the `iss` claim wouldn't match an
  issuer-uri check. See the comment in `api-gateway/application.yml` for
  the full reasoning; in production you'd instead configure Keycloak's
  `KC_HOSTNAME` so internal/external URLs agree and use `issuer-uri`.
- `OpenApiConfig` registers an OAuth2 `SecurityScheme` whose `password`
  and `clientCredentials` flows both point at Keycloak's real token
  endpoint — that's what makes Swagger UI's **Authorize** dialog able to
  fetch a token itself instead of you needing a separate curl call.
- `keycloak/realm-export.json` is auto-imported by Keycloak on first boot
  (`start-dev --import-realm`), so `gateway-client` and the `demo` user
  exist with no manual setup.

### Vert.x + Postgres services, 50 workers each

- Each service module now depends on `vertx-core`, `vertx-web`, and
  `vertx-pg-client` (versions managed by importing `vertx-stack-depchain`
  in the root POM), alongside `spring-boot-starter` — Spring Boot just
  bootstraps the process and binds `application.yml`/env vars
  (`spring.main.web-application-type: none`, since Vert.x owns the HTTP
  server, not Spring MVC).
- The `Application` class (`InventoryServiceApplication`, etc.) builds one
  shared, non-blocking `PgPool`, runs a `CREATE TABLE IF NOT EXISTS`
  migration once, then deploys `verticle.instances` (default **50**)
  instances of the verticle via `vertx.deployVerticle(() -> new
  InventoryVerticle(pool, port), new DeploymentOptions().setInstances(50))`.
- Every instance calls `vertx.createHttpServer().listen(port)` on the
  **same** port — Vert.x automatically round-robins incoming connections
  across all instances sharing that port, and they all share the one
  `PgPool` (itself internally pooled, `db.pool-max-size`, default 20
  connections) for non-blocking database access. That's the "50 workers"
  each service runs.
- Data actually persists now: `reservations`, `charges`, and `shipments`
  are real tables in `inventory_db`/`payment_db`/`shipping_db` on the
  `saga-postgres` container, created automatically on first boot.

### Circuit breaker → compensation

- `CircuitBreakerConfig` registers three named `CircuitBreaker`s
  (`inventory-service`, `payment-service`, `shipping-service`) with a
  count-based sliding window, 50% failure-rate trip threshold, and a 10s
  open-state cooldown.
- `OrderActivitiesImpl` runs each *forward* step (`reserveInventory`,
  `processPayment`, `createShipment`) through `breaker.executeSupplier(...)`.
  A downstream failure — or the breaker itself refusing the call while
  OPEN — both surface as a thrown exception from the activity method.
- Compensating calls (`releaseInventory`, `refundPayment`,
  `cancelShipment`) deliberately **skip** the breaker: even if a service
  looked unhealthy a moment ago, we still want to *attempt* the rollback
  rather than short-circuit it — Temporal's per-activity retry policy is
  what provides resilience there instead.
- No special wiring was needed to make "circuit breaker trips →
  compensation runs": `OrderSagaWorkflowImpl`'s existing `try { ... }
  catch (Exception e) { saga.compensate(); }` already treats *any*
  activity exception the same way, and a breaker-blocked call is just
  another activity exception from the workflow's point of view.

## Differences from the previous version

| | Before | Now |
|---|---|---|
| API gateway auth | None | Keycloak JWT Bearer, enforced via Spring Security |
| API docs | None | Swagger UI at `/swagger-ui.html`, OAuth2-aware |
| inventory/payment/shipping | Plain Spring MVC, in-memory `Map` | Spring Boot + Vert.x, Postgres-backed, 50 worker verticles each |
| Resilience on outbound calls | Temporal's built-in activity retries only | Retries **+** a circuit breaker per downstream service |

## Extending this demo

- Swap the Resource Owner Password flow for Authorization Code + PKCE for
  a production-realistic login (the password flow is convenient for a
  demo/Swagger UI but isn't recommended for real user-facing apps).
- Add per-service circuit breaker metrics to a `/actuator/circuitbreakers`
  style endpoint, or export them to Prometheus.
- Point `DB_POOL_MAX_SIZE` / `VERTICLE_INSTANCES` at different values per
  service based on real load — they're already fully externalized via env
  vars in `docker-compose.yml`.
- Extract `OrderSagaWorkflow` + models into a shared `saga-api` module
  (see previous README note) now that there are even more moving pieces
  worth keeping in sync.
