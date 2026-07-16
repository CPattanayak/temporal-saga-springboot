package com.example.payment.controller;

import com.example.payment.model.ChargeRequest;
import com.example.payment.model.OrderIdRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    private final Map<String, Object> charges = new ConcurrentHashMap<>();

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /**
     * Charge the customer. Set simulateFailure=true to force a decline
     * and trigger compensation (release inventory).
     */
    @PostMapping("/charge")
    public ResponseEntity<?> charge(@RequestBody ChargeRequest req) {
        log.info("charge request for order {}: ${}", req.getOrderId(), req.getAmount());

        if (req.isSimulateFailure()) {
            log.info("simulated card decline for order {}", req.getOrderId());
            return ResponseEntity.status(HttpStatus.PAYMENT_REQUIRED)
                    .body(Map.of("error", "Card declined"));
        }

        String chargeId = "chg_" + req.getOrderId() + "_" + System.currentTimeMillis();
        charges.put(req.getOrderId(), Map.of(
                "chargeId", chargeId,
                "amount", req.getAmount(),
                "chargedAt", Instant.now().toString()
        ));
        return ResponseEntity.ok(Map.of("orderId", req.getOrderId(), "chargeId", chargeId, "status", "CHARGED"));
    }

    /** Compensation: refund a previously successful charge. */
    @PostMapping("/refund")
    public ResponseEntity<?> refund(@RequestBody OrderIdRequest req) {
        Object charge = charges.get(req.getOrderId());
        log.info("refunding order {} charge={}", req.getOrderId(), charge);
        charges.remove(req.getOrderId());
        return ResponseEntity.ok(Map.of("orderId", req.getOrderId(), "status", "REFUNDED"));
    }

    @GetMapping("/charges/{orderId}")
    public ResponseEntity<?> get(@PathVariable String orderId) {
        Object c = charges.get(orderId);
        if (c == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(c);
    }
}
