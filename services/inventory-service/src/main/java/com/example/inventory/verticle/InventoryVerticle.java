package com.example.inventory.verticle;

import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.pgclient.PgPool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

/**
 * One instance of this verticle is deployed per worker (50 by default, see
 * application.yml). All instances share the same reactive PgPool passed in
 * via the constructor and bind to the SAME HTTP port — Vert.x transparently
 * round-robins incoming connections across every instance, so this class
 * itself stays completely stateless.
 */
public class InventoryVerticle extends AbstractVerticle {

    private final PgPool pool;
    private final int port;

    public InventoryVerticle(PgPool pool, int port) {
        this.pool = pool;
        this.port = port;
    }

    @Override
    public void start(Promise<Void> startPromise) {
        Router router = Router.router(vertx);
        router.route().handler(BodyHandler.create());

        router.get("/health").handler(ctx -> ctx.json(new JsonObject().put("status", "ok")));
        router.post("/reserve").handler(this::reserve);
        router.post("/release").handler(this::release);
        router.get("/reservations/:orderId").handler(this::getReservation);

        vertx.createHttpServer()
                .requestHandler(router)
                .listen(port)
                .onSuccess(server -> startPromise.complete())
                .onFailure(startPromise::fail);
    }

    /**
     * Reserve stock for an order. Set simulateFailure=true to force this
     * step to fail (e.g. "out of stock") and trigger the saga's
     * compensation chain.
     */
    private void reserve(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        String orderId = body.getString("orderId");
        boolean simulateFailure = body.getBoolean("simulateFailure", false);
        JsonArray items = body.getJsonArray("items", new JsonArray());

        System.out.println("[inventory] reserve request for order " + orderId + " items=" + items);

        if (simulateFailure) {
            System.out.println("[inventory] simulated failure reserving order " + orderId);
            respond(ctx, 409, new JsonObject().put("error", "Insufficient stock"));
            return;
        }

        pool.preparedQuery(
                "INSERT INTO reservations (order_id, items) VALUES ($1, $2::jsonb) " +
                        "ON CONFLICT (order_id) DO UPDATE SET items = EXCLUDED.items, reserved_at = now()")
                .execute(Tuple.of(orderId, items.encode()))
                .onSuccess(rows -> respond(ctx, 200, new JsonObject()
                        .put("orderId", orderId).put("status", "RESERVED")))
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    /** Compensation: release a previously made reservation. */
    private void release(RoutingContext ctx) {
        String orderId = ctx.body().asJsonObject().getString("orderId");
        System.out.println("[inventory] releasing reservation for order " + orderId);

        pool.preparedQuery("DELETE FROM reservations WHERE order_id = $1")
                .execute(Tuple.of(orderId))
                .onSuccess(rows -> respond(ctx, 200, new JsonObject()
                        .put("orderId", orderId).put("status", "RELEASED")))
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    private void getReservation(RoutingContext ctx) {
        String orderId = ctx.pathParam("orderId");
        pool.preparedQuery("SELECT items, reserved_at FROM reservations WHERE order_id = $1")
                .execute(Tuple.of(orderId))
                .onSuccess(rows -> {
                    if (rows.size() == 0) {
                        ctx.response().setStatusCode(404).end();
                        return;
                    }
                    Row row = rows.iterator().next();
                    JsonObject result = new JsonObject()
                            .put("orderId", orderId)
                            .put("items", new JsonArray(row.getString("items")))
                            .put("reservedAt", row.getOffsetDateTime("reserved_at").toString());
                    respond(ctx, 200, result);
                })
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    private void respond(RoutingContext ctx, int statusCode, JsonObject body) {
        ctx.response()
                .setStatusCode(statusCode)
                .putHeader("content-type", "application/json")
                .end(body.encode());
    }
}
