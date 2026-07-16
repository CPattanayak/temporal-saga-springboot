# Temporal Saga Orchestration Demo — Spring Boot Edition

The same order-processing saga as the Node.js version, rebuilt on
**Spring Boot 3 + Java 17** using the **Temporal Java SDK**. Instead of a
hand-rolled compensation stack, this version uses Temporal's built-in
`io.temporal.workflow.Saga` helper, which is purpose-built for exactly this
pattern.

## Scenario

```
                       ┌────────────────────┐
   POST /orders  ───▶  │   api-gateway         │  (Spring Boot, starts a workflow)
                       └─────────┬───────────┘
                                 │
                                 ▼
                       ┌────────────────────┐
                       │  temporal-worker       │  (Spring Boot, the saga orchestrator)
                       │  OrderSagaWorkflowImpl │
                       └─────────┬───────────┘
              1. reserve         │ 2. charge          3. ship
                     ▼           ▼           ▼
         ┌──────────────┐ ┌──────────────┐ ┌──────────────┐
         │  inventory-   │ │  payment-     │ │  shipping-    │
         │  service      │ │  service      │ │  service      │
         │ (Spring Boot) │ │ (Spring Boot) │ │ (Spring Boot) │
         └──────────────┘ └──────────────┘ └──────────────┘
```

## Project layout — Maven multi-module reactor

```
temporal-saga-springboot/
├── pom.xml                         # ROOT parent POM (packaging=pom)
├── docker-compose.yml
├── temporal-worker/                # Child module — the saga orchestrator
│   ├── pom.xml                     #   <parent> = root pom
│   └── src/main/java/com/example/saga/
│       ├── workflow/OrderSagaWorkflow.java        # Workflow interface
│       ├── workflow/OrderSagaWorkflowImpl.java     # Saga logic + compensation
│       ├── activities/OrderActivities.java         # Activity interface
│       ├── activities/OrderActivitiesImpl.java      # RestTemplate calls to services
│       ├── config/TemporalWorkerConfig.java         # Wires up WorkerFactory as Spring beans
│       └── model/                                   # PlaceOrderInput, OrderItem, OrderSagaResult
├── api-gateway/                    # Child module — REST API that starts/queries sagas
│   ├── pom.xml                     #   <parent> = root pom
│   └── src/main/java/com/example/gateway/
│       ├── controller/OrderController.java          # POST /orders, GET /orders/{id}/status|result
│       ├── config/TemporalClientConfig.java          # WorkflowClient bean
│       └── workflow/OrderSagaWorkflow.java           # Client-side copy of the workflow interface
└── services/                       # Child module — AGGREGATOR (packaging=pom)
    ├── pom.xml                     #   <parent> = root pom, <modules> = the 3 below
    ├── inventory-service/          #   Grandchild module — POST /reserve, /release
    │   └── pom.xml                 #     <parent> = services pom
    ├── payment-service/            #   Grandchild module — POST /charge, /refund
    │   └── pom.xml                 #     <parent> = services pom
    └── shipping-service/           #   Grandchild module — POST /ship, /cancel
        └── pom.xml                 #     <parent> = services pom
```

**Parent/child relationships:**

- **`pom.xml` (root)** — `packaging=pom`, no source code. Declares
  `<modules>` for the whole reactor (`temporal-worker`, `api-gateway`,
  `services`) and centralizes shared versions via `<dependencyManagement>`
  (imports the `spring-boot-dependencies` BOM, pins `temporal-sdk`) and
  `<pluginManagement>` (pins `spring-boot-maven-plugin`).
- **`services/pom.xml`** — itself `packaging=pom`, a child of the root
  *and* a parent to the three participant services. This is the "other
  services module" grouping: `inventory-service`, `payment-service`, and
  `shipping-service` all declare `<parent>services</parent>`, so they
  inherit the root's dependency/plugin versions transitively.
- **`temporal-worker/pom.xml`** and **`api-gateway/pom.xml`** — children
  of the root pom directly (they're not "just another participant
  service", so they sit one level up from the `services` grouping).

Because versions are centralized in the root POM's `dependencyManagement`,
every child module's own `pom.xml` just lists dependencies **without a
`<version>`** — e.g. `inventory-service/pom.xml` only needs
`spring-boot-starter-web` and `spring-boot-starter-actuator` by
groupId/artifactId, and the version comes from the parent chain.

You can build the entire reactor from the root in one shot:

```bash
mvn -q -B package -DskipTests
```

or build/test just one module (Maven resolves its parents automatically):

```bash
mvn -q -B -pl services/inventory-service -am package
```

In a larger real-world project you'd typically also pull `OrderSagaWorkflow`
and the model classes out into a shared `saga-api` module (added to the
root's `<modules>`) instead of `api-gateway` keeping its own copy of the
workflow interface — left duplicated here to keep each module a
standalone, copy-pasteable example.

## The saga logic itself

`OrderSagaWorkflowImpl.placeOrder(...)` — this is the whole pattern:

```java
Saga saga = new Saga(new Saga.Options.Builder().setParallelCompensation(false).build());

try {
    activities.reserveInventory(orderId, items, failInventory);
    saga.addCompensation(activities::releaseInventory, orderId);

    String chargeId = activities.processPayment(orderId, amount, failPayment);
    saga.addCompensation(activities::refundPayment, orderId);

    String trackingId = activities.createShipment(orderId, address, failShipping);

    return OrderSagaResult.completed(orderId, chargeId, trackingId);
} catch (Exception e) {
    saga.compensate(); // runs registered compensations in reverse order
    return OrderSagaResult.compensated(orderId, failedStep);
}
```

`Saga` is part of `temporal-sdk` itself (`io.temporal.workflow.Saga`) — you
don't need to build your own compensation-stack data structure, and it
supports both sequential (`setParallelCompensation(false)`, used here) and
parallel compensation.

Each activity method (`reserveInventory`, `processPayment`, etc.) has its
own `RetryOptions` on the activity stub, so Temporal retries a failing
step a few times before the workflow gives up and starts compensating —
same as the Node.js version.

## Running it

Requires Docker and Docker Compose. First build pulls Maven Central for
every module, so expect the first `docker compose up --build` to take a
few minutes.

```bash
docker compose up --build
```

| Service            | URL                    |
|---------------------|------------------------|
| Temporal Web UI     | http://localhost:8080  |
| API gateway         | http://localhost:3000  |
| inventory-service   | http://localhost:3002  |
| payment-service     | http://localhost:3001  |
| shipping-service    | http://localhost:3003  |

Wait for `temporal-worker` to log `[temporal-worker] started, polling task
queue` before sending requests.

### Happy path

```bash
curl -X POST http://localhost:3000/orders \
  -H "Content-Type: application/json" \
  -d '{
    "items": [{"sku": "WIDGET-1", "qty": 2}],
    "amount": 59.99,
    "shippingAddress": "42 Wallaby Way, Sydney"
  }'
```

```bash
curl http://localhost:3000/orders/<orderId>/result
```

```json
{
  "orderId": "order-...",
  "status": "COMPLETED",
  "chargeId": "chg_...",
  "trackingId": "trk_..."
}
```

### Triggering compensation

```bash
curl -X POST http://localhost:3000/orders \
  -H "Content-Type: application/json" \
  -d '{
    "items": [{"sku": "WIDGET-1", "qty": 1}],
    "amount": 19.99,
    "shippingAddress": "1 Infinite Loop",
    "failShipping": true
  }'
```

```json
{
  "orderId": "order-...",
  "status": "COMPENSATED",
  "failedStep": "CREATING_SHIPMENT"
}
```

Watch `payment-service` and `inventory-service` logs — `/refund` and
`/release` get invoked automatically. Flip `failInventory` or
`failPayment` to `true` instead, to see the saga stop even earlier.

### Polling progress mid-flight

```bash
curl http://localhost:3000/orders/<orderId>/status
```

### Watching it in the Temporal UI

http://localhost:8080 — find the workflow by `orderId`, inspect the Event
History to see every activity call, retry, and compensation as a durable,
auditable record.

## Differences from the Node.js version

| | Node.js (`@temporalio/*`) | Spring Boot (`temporal-sdk` Java) |
|---|---|---|
| Compensation | Manual `Array` used as a LIFO stack | Built-in `io.temporal.workflow.Saga` helper |
| Workflow definition | Plain async function + `proxyActivities` | `@WorkflowInterface`/`@WorkflowMethod` + impl class |
| Activities | Plain async functions | `@ActivityInterface`/`@ActivityMethod` + impl class, injected as a Spring `@Component` |
| Worker bootstrap | Small standalone script (`worker.ts`) | Spring `@Configuration` registering a `WorkerFactory` bean, started via `@PostConstruct` |
| HTTP calls out to services | `axios` | `RestTemplate` |

The workflow *shape* (reserve → charge → ship, compensate in reverse on
failure) is identical — Temporal's durable-execution guarantees don't
change based on which SDK you use.

## Extending this demo

- Add a 4th step (e.g. `notification-service`) — one new activity method,
  one `saga.addCompensation(...)` call, two lines in the workflow.
- Swap `RestTemplate` for `WebClient`, gRPC, or a message queue inside the
  activities — the workflow code doesn't need to change.
- Add a Signal method to support cancelling an in-flight order.
- Extract the shared workflow interface + models into their own Maven
  module (`saga-api`) once you have more than one client of the workflow.
