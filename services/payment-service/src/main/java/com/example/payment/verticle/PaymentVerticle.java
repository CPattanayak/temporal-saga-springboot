package com.example.payment.verticle;

import io.vertx.core.AbstractVerticle;
import io.vertx.core.Promise;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.vertx.ext.web.handler.BodyHandler;
import io.vertx.pgclient.PgPool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

import java.math.BigDecimal;

public class PaymentVerticle extends AbstractVerticle {

    private final PgPool pool;
    private final int port;

    public PaymentVerticle(PgPool pool, int port) {
        this.pool = pool;
        this.port = port;
    }

    @Override
    public void start(Promise<Void> startPromise) {
        Router router = Router.router(vertx);
        router.route().handler(BodyHandler.create());

        router.get("/health").handler(ctx -> ctx.json(new JsonObject().put("status", "ok")));
        router.post("/charge").handler(this::charge);
        router.post("/refund").handler(this::refund);
        router.get("/charges/:orderId").handler(this::getCharge);

        vertx.createHttpServer()
                .requestHandler(router)
                .listen(port)
                .onSuccess(server -> startPromise.complete())
                .onFailure(startPromise::fail);
    }

    /**
     * Charge the customer. Set simulateFailure=true to force a decline
     * and trigger compensation (release inventory).
     */
    private void charge(RoutingContext ctx) {
        JsonObject body = ctx.body().asJsonObject();
        String orderId = body.getString("orderId");
        double amount = body.getDouble("amount", 0.0);
        boolean simulateFailure = body.getBoolean("simulateFailure", false);

        System.out.println("[payment] charge request for order " + orderId + ": $" + amount);

        if (simulateFailure) {
            System.out.println("[payment] simulated card decline for order " + orderId);
            respond(ctx, 402, new JsonObject().put("error", "Card declined"));
            return;
        }

        String chargeId = "chg_" + orderId + "_" + System.currentTimeMillis();

        pool.preparedQuery(
                "INSERT INTO charges (order_id, charge_id, amount) VALUES ($1, $2, $3) " +
                        "ON CONFLICT (order_id) DO UPDATE SET charge_id = EXCLUDED.charge_id, " +
                        "amount = EXCLUDED.amount, charged_at = now()")
                .execute(Tuple.of(orderId, chargeId, BigDecimal.valueOf(amount)))
                .onSuccess(rows -> respond(ctx, 200, new JsonObject()
                        .put("orderId", orderId).put("chargeId", chargeId).put("status", "CHARGED")))
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    /** Compensation: refund a previously successful charge. */
    private void refund(RoutingContext ctx) {
        String orderId = ctx.body().asJsonObject().getString("orderId");
        System.out.println("[payment] refunding order " + orderId);

        pool.preparedQuery("DELETE FROM charges WHERE order_id = $1")
                .execute(Tuple.of(orderId))
                .onSuccess(rows -> respond(ctx, 200, new JsonObject()
                        .put("orderId", orderId).put("status", "REFUNDED")))
                .onFailure(err -> respond(ctx, 500, new JsonObject().put("error", err.getMessage())));
    }

    private void getCharge(RoutingContext ctx) {
        String orderId = ctx.pathParam("orderId");
        pool.preparedQuery("SELECT charge_id, amount, charged_at FROM charges WHERE order_id = $1")
                .execute(Tuple.of(orderId))
                .onSuccess(rows -> {
                    if (rows.size() == 0) {
                        ctx.response().setStatusCode(404).end();
                        return;
                    }
                    Row row = rows.iterator().next();
                    JsonObject result = new JsonObject()
                            .put("orderId", orderId)
                            .put("chargeId", row.getString("charge_id"))
                            .put("amount", row.getBigDecimal("amount"))
                            .put("chargedAt", row.getOffsetDateTime("charged_at").toString());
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
