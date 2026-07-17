package com.example.saga.activities;

import com.example.saga.model.OrderItem;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.temporal.activity.Activity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Component
public class OrderActivitiesImpl implements OrderActivities {

    private final RestTemplate restTemplate;

    // One breaker per downstream service — a struggling payment-service
    // shouldn't trip the breaker guarding inventory-service, and vice versa.
    private final CircuitBreaker inventoryBreaker;
    private final CircuitBreaker paymentBreaker;
    private final CircuitBreaker shippingBreaker;

    @Value("${services.inventory-url}")
    private String inventoryUrl;

    @Value("${services.payment-url}")
    private String paymentUrl;

    @Value("${services.shipping-url}")
    private String shippingUrl;

    public OrderActivitiesImpl(RestTemplate restTemplate, CircuitBreakerRegistry registry) {
        this.restTemplate = restTemplate;
        this.inventoryBreaker = registry.circuitBreaker("inventory-service");
        this.paymentBreaker = registry.circuitBreaker("payment-service");
        this.shippingBreaker = registry.circuitBreaker("shipping-service");
    }

    @Override
    public void reserveInventory(String orderId, List<OrderItem> items, boolean simulateFailure) {

        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("items", items);
        body.put("simulateFailure", simulateFailure);

        callThrough(inventoryBreaker, "reserveInventory", () ->
                restTemplate.postForObject(inventoryUrl + "/reserve", body, Map.class));
    }

    @Override
    public void releaseInventory(String orderId) {
//        Activity.getExecutionContext().getLogger().info("Compensating: releasing inventory for order {}", orderId);
        // Compensations intentionally bypass the breaker: even if the
        // service is flaky, we still want to attempt the rollback rather
        // than short-circuit it — Temporal's activity retries provide the
        // resilience here instead.
        restTemplate.postForObject(inventoryUrl + "/release", Map.of("orderId", orderId), Map.class);
    }

    @Override
    public String processPayment(String orderId, double amount, boolean simulateFailure) {
//        Activity.getExecutionContext().getLogger().info("Processing payment for order {}: {}", orderId, amount);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("amount", amount);
        body.put("simulateFailure", simulateFailure);

        Map<?, ?> response = callThrough(paymentBreaker, "processPayment", () ->
                restTemplate.postForObject(paymentUrl + "/charge", body, Map.class));
        return response == null ? null : (String) response.get("chargeId");
    }

    @Override
    public void refundPayment(String orderId) {
//        Activity.getExecutionContext().getLogger().info("Compensating: refunding payment for order {}", orderId);
        restTemplate.postForObject(paymentUrl + "/refund", Map.of("orderId", orderId), Map.class);
    }

    @Override
    public String createShipment(String orderId, String address, boolean simulateFailure) {
//        Activity.getExecutionContext().getLogger().info("Creating shipment for order {} -> {}", orderId, address);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("address", address);
        body.put("simulateFailure", simulateFailure);

        Map<?, ?> response = callThrough(shippingBreaker, "createShipment", () ->
                restTemplate.postForObject(shippingUrl + "/ship", body, Map.class));
        return response == null ? null : (String) response.get("trackingId");
    }

    @Override
    public void cancelShipment(String orderId) {
//        Activity.getExecutionContext().getLogger().info("Compensating: cancelling shipment for order {}", orderId);
        restTemplate.postForObject(shippingUrl + "/cancel", Map.of("orderId", orderId), Map.class);
    }

    /**
     * Runs the given call through the given circuit breaker. If the breaker
     * is OPEN, this throws CallNotPermittedException immediately (no
     * network call is even attempted). If it's CLOSED/HALF_OPEN, the call
     * runs normally and its outcome (success/failure) is recorded to the
     * breaker's sliding window. Either way, a failure here propagates as
     * an activity exception, which is exactly what lets
     * OrderSagaWorkflowImpl's try/catch trigger saga.compensate().
     */
    private <T> T callThrough(CircuitBreaker breaker, String activityName, Supplier<T> call) {
        try {
            return breaker.executeSupplier(call);
        } catch (RestClientException e) {
//            Activity.getExecutionContext().getLogger()
//                    .warn("{} failed calling downstream service: {}", activityName, e.getMessage());
            throw e;
        } catch (Exception e) {
            // Includes io.github.resilience4j.circuitbreaker.CallNotPermittedException
            // when the breaker is OPEN.
//            Activity.getExecutionContext().getLogger()
//                    .warn("{} blocked or failed via circuit breaker [{}]: {}",
//                            activityName, breaker.getState(), e.getMessage());
            throw e;
        }
    }
}
