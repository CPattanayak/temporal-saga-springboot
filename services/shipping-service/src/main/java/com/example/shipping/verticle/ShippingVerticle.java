package com.example.shipping.verticle;

import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.pgclient.PgPool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

public class ShippingVerticle extends AbstractVerticle {

    private final PgPool pool;
    private final int port;

    public ShippingVerticle(PgPool pool, int port) {
        this.pool = pool;
        this.port = port;
    }

    @Override
    public void start(Promise<Void> startPromise) {
        Router router = Router.router(vertx);
        router.route().handler(BodyHandler.create());

        router.get("/health").handler(ctx -> ctx.json(new JsonObject().put("status", "ok")));
        router.post("/ship").handler(this::ship);
        router.post("/cancel").handler(this::cancel);
        router.get("/shipments/:orderId").handler(this::getShipment);

        vertx.createHttpServer()
                .requestHandler(router)
                .listen(port)
                .onSuccess(server -> startPromise.complete())
                .onFailure(startPromise::fail);
    }

    /**
     * Create a shipment. Set simulateFailure=true to force a failure
     * (e.g. "no carrier available") and trigger compensation (refund
     * payment + release inventory).
     */
    private void ship(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        String orderId = body.getString("orderId");
        String address = body.getString("address");
        boolean simulateFailure = body.getBoolean("simulateFailure", false);

        System.out.println("[shipping] ship request for order " + orderId + " -> " + address);

        if (simulateFailure) {
            System.out.println("[shipping] simulated failure shipping order " + orderId);
            respond(ctx, 503, new JsonObject().put("error", "No carrier available"));
            return;
        }

        String trackingId = "trk_" + orderId + "_" + System.currentTimeMillis();

        pool.preparedQuery(
                "INSERT INTO shipments (order_id, tracking_id, address) VALUES ($1, $2, $3) " +
                        "ON CONFLICT (order_id) DO UPDATE SET tracking_id = EXCLUDED.tracking_id, " +
                        "address = EXCLUDED.address, shipped_at = now()")
                .execute(Tuple.of(orderId, trackingId, address))
                .onSuccess(rows -> respond(ctx, 200, new JsonObject()
                        .put("orderId", orderId).put("trackingId", trackingId).put("status", "SHIPPED")))
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    /** Compensation: cancel a previously created shipment. */
    private void cancel(RoutingContext ctx) {
        String orderId = ctx.body().asJsonObject().getString("orderId");
        System.out.println("[shipping] cancelling shipment for order " + orderId);

        pool.preparedQuery("DELETE FROM shipments WHERE order_id = $1")
                .execute(Tuple.of(orderId))
                .onSuccess(rows -> respond(ctx, 200, new JsonObject()
                        .put("orderId", orderId).put("status", "CANCELLED")))
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    private void getShipment(RoutingContext ctx) {
        String orderId = ctx.pathParam("orderId");
        pool.preparedQuery("SELECT tracking_id, address, shipped_at FROM shipments WHERE order_id = $1")
                .execute(Tuple.of(orderId))
                .onSuccess(rows -> {
                    if (rows.size() == 0) {
                        ctx.response().setStatusCode(404).end();
                        return;
                    }
                    Row row = rows.iterator().next();
                    JsonObject result = new JsonObject()
                            .put("orderId", orderId)
                            .put("trackingId", row.getString("tracking_id"))
                            .put("address", row.getString("address"))
                            .put("shippedAt", row.getOffsetDateTime("shipped_at").toString());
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
