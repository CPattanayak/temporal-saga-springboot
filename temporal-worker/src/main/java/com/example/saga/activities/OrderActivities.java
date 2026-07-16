package com.example.saga.activities;

import com.example.saga.model.OrderItem;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

import java.util.List;

/**
 * Each method here wraps a single call to a microservice. Activities are
 * the only place allowed to do I/O (HTTP, DB, etc). Temporal automatically
 * retries a failed activity per its RetryOptions (configured where the
 * stub is created in the workflow) before giving up and letting the
 * workflow run compensation via Saga.
 */
@ActivityInterface
public interface OrderActivities {

    @ActivityMethod
    void reserveInventory(String orderId, List<OrderItem> items, boolean simulateFailure);

    @ActivityMethod
    void releaseInventory(String orderId);

    @ActivityMethod
    String processPayment(String orderId, double amount, boolean simulateFailure);

    @ActivityMethod
    void refundPayment(String orderId);

    @ActivityMethod
    String createShipment(String orderId, String address, boolean simulateFailure);

    @ActivityMethod
    void cancelShipment(String orderId);
}
