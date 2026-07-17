package com.example.inventory;

import com.example.inventory.verticle.InventoryVerticle;
import io.vertx.core.DeploymentOptions;
import io.vertx.core.Vertx;
import io.vertx.pgclient.PgConnectOptions;
import io.vertx.pgclient.PgPool;
import io.vertx.sqlclient.PoolOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@SpringBootApplication
public class InventoryServiceApplication implements CommandLineRunner {

    @Value("${server.port}")
    private int port;

    @Value("${verticle.instances}")
    private int verticleInstances;

    @Value("${db.host}")
    private String dbHost;
    @Value("${db.port}")
    private int dbPort;
    @Value("${db.name}")
    private String dbName;
    @Value("${db.user}")
    private String dbUser;
    @Value("${db.password}")
    private String dbPassword;
    @Value("${db.pool-max-size}")
    private int dbPoolMaxSize;

    public static void main(String[] args) {
        SpringApplication.run(InventoryServiceApplication.class, args);
    }

    @Override
    public void run(String... args) throws Exception {
        Vertx vertx = Vertx.vertx();

        PgConnectOptions connectOptions = new PgConnectOptions()
                .setHost(dbHost)
                .setPort(dbPort)
                .setDatabase(dbName)
                .setUser(dbUser)
                .setPassword(dbPassword);

        // One shared, non-blocking connection pool used by every worker
        // verticle instance below — reactive drivers are designed to be
        // shared across many concurrent handlers this way.
        PoolOptions poolOptions = new PoolOptions().setMaxSize(dbPoolMaxSize);
        PgPool pool = PgPool.pool(vertx, connectOptions, poolOptions);

        System.out.println("[inventory-service] running schema migration...");
        pool.query("CREATE TABLE IF NOT EXISTS reservations (" +
                        "order_id VARCHAR(255) PRIMARY KEY, " +
                        "items JSONB NOT NULL, " +
                        "reserved_at TIMESTAMPTZ NOT NULL DEFAULT now())")
                .execute()
                .toCompletionStage()
                .toCompletableFuture()
                .get(30, TimeUnit.SECONDS);

        DeploymentOptions deploymentOptions = new DeploymentOptions().setInstances(verticleInstances);

        CountDownLatch latch = new CountDownLatch(1);
        vertx.deployVerticle(() -> new InventoryVerticle(pool, port), deploymentOptions)
                .onSuccess(id -> {
                    System.out.println("[inventory-service] deployed " + verticleInstances
                            + " Vert.x worker verticle instances, listening on port " + port);
                    latch.countDown();
                })
                .onFailure(err -> {
                    err.printStackTrace();
                    latch.countDown();
                });
        latch.await();
    }
}
