package com.example.saga.activities;

import com.example.saga.model.OrderItem;
import io.temporal.activity.Activity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class OrderActivitiesImpl implements OrderActivities {

    private static final Logger log = LoggerFactory.getLogger(OrderActivitiesImpl.class);

    private final RestTemplate restTemplate;

    @Value("${services.inventory-url}")
    private String inventoryUrl;

    @Value("${services.payment-url}")
    private String paymentUrl;

    @Value("${services.shipping-url}")
    private String shippingUrl;

    public OrderActivitiesImpl(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Override
    public void reserveInventory(String orderId, List<OrderItem> items, boolean simulateFailure) {
        log.info("Reserving inventory for order {}", orderId);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("items", items);
        body.put("simulateFailure", simulateFailure);
        restTemplate.postForObject(inventoryUrl + "/reserve", body, Map.class);
    }

    @Override
    public void releaseInventory(String orderId) {
        log.info("Compensating: releasing inventory for order {}", orderId);
        restTemplate.postForObject(inventoryUrl + "/release", Map.of("orderId", orderId), Map.class);
    }

    @Override
    public String processPayment(String orderId, double amount, boolean simulateFailure) {
       log.info("Processing payment for order {}: {}", orderId, amount);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("amount", amount);
        body.put("simulateFailure", simulateFailure);
        Map<?, ?> response = restTemplate.postForObject(paymentUrl + "/charge", body, Map.class);
        return response == null ? null : (String) response.get("chargeId");
    }

    @Override
    public void refundPayment(String orderId) {
        log.info("Compensating: refunding payment for order {}", orderId);
        restTemplate.postForObject(paymentUrl + "/refund", Map.of("orderId", orderId), Map.class);
    }

    @Override
    public String createShipment(String orderId, String address, boolean simulateFailure) {
        log.info("Creating shipment for order {} -> {}", orderId, address);
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("address", address);
        body.put("simulateFailure", simulateFailure);
        Map<?, ?> response = restTemplate.postForObject(shippingUrl + "/ship", body, Map.class);
        return response == null ? null : (String) response.get("trackingId");
    }

    @Override
    public void cancelShipment(String orderId) {
        log.info("Compensating: cancelling shipment for order {}", orderId);
        restTemplate.postForObject(shippingUrl + "/cancel", Map.of("orderId", orderId), Map.class);
    }
}
