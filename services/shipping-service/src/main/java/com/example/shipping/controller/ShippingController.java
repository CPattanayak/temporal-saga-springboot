package com.example.shipping.controller;

import com.example.shipping.model.OrderIdRequest;
import com.example.shipping.model.ShipRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class ShippingController {

    private static final Logger log = LoggerFactory.getLogger(ShippingController.class);

    private final Map<String, Object> shipments = new ConcurrentHashMap<>();

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /**
     * Create a shipment. Set simulateFailure=true to force a failure
     * (e.g. "no carrier available") and trigger compensation
     * (refund payment + release inventory).
     */
    @PostMapping("/ship")
    public ResponseEntity<?> ship(@RequestBody ShipRequest req) {
        log.info("ship request for order {} -> {}", req.getOrderId(), req.getAddress());

        if (req.isSimulateFailure()) {
            log.info("simulated failure shipping order {}", req.getOrderId());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "No carrier available"));
        }

        String trackingId = "trk_" + req.getOrderId() + "_" + System.currentTimeMillis();
        shipments.put(req.getOrderId(), Map.of(
                "trackingId", trackingId,
                "address", req.getAddress(),
                "shippedAt", Instant.now().toString()
        ));
        return ResponseEntity.ok(Map.of("orderId", req.getOrderId(), "trackingId", trackingId, "status", "SHIPPED"));
    }

    /** Compensation: cancel a previously created shipment. */
    @PostMapping("/cancel")
    public ResponseEntity<?> cancel(@RequestBody OrderIdRequest req) {
        log.info("cancelling shipment for order {}", req.getOrderId());
        shipments.remove(req.getOrderId());
        return ResponseEntity.ok(Map.of("orderId", req.getOrderId(), "status", "CANCELLED"));
    }

    @GetMapping("/shipments/{orderId}")
    public ResponseEntity<?> get(@PathVariable String orderId) {
        Object s = shipments.get(orderId);
        if (s == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(s);
    }
}
