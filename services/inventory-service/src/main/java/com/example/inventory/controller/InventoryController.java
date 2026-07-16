package com.example.inventory.controller;

import com.example.inventory.model.OrderIdRequest;
import com.example.inventory.model.ReserveRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class InventoryController {

    private static final Logger log = LoggerFactory.getLogger(InventoryController.class);

    // naive in-memory "reservations" store, keyed by orderId
    private final Map<String, Object> reservations = new ConcurrentHashMap<>();

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /**
     * Reserve stock for an order. Set simulateFailure=true to force this
     * step to fail (e.g. "out of stock") and trigger the saga's
     * compensation chain.
     */
    @PostMapping("/reserve")
    public ResponseEntity<?> reserve(@RequestBody ReserveRequest req) {
        log.info("reserve request for order {} items={}", req.getOrderId(), req.getItems());

        if (req.isSimulateFailure()) {
            log.info("simulated failure reserving order {}", req.getOrderId());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Insufficient stock"));
        }

        reservations.put(req.getOrderId(), Map.of(
                "items", req.getItems(),
                "reservedAt", Instant.now().toString()
        ));
        return ResponseEntity.ok(Map.of("orderId", req.getOrderId(), "status", "RESERVED"));
    }

    /** Compensation: release a previously made reservation. */
    @PostMapping("/release")
    public ResponseEntity<?> release(@RequestBody OrderIdRequest req) {
        log.info("releasing reservation for order {}", req.getOrderId());
        reservations.remove(req.getOrderId());
        return ResponseEntity.ok(Map.of("orderId", req.getOrderId(), "status", "RELEASED"));
    }

    @GetMapping("/reservations/{orderId}")
    public ResponseEntity<?> get(@PathVariable String orderId) {
        Object r = reservations.get(orderId);
        if (r == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(r);
    }
}
