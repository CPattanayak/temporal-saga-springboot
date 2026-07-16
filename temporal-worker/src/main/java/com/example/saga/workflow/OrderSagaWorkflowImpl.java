package com.example.saga.workflow;

import com.example.saga.activities.OrderActivities;
import com.example.saga.model.OrderSagaResult;
import com.example.saga.model.PlaceOrderInput;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Saga;
import io.temporal.workflow.Workflow;
import org.slf4j.Logger;

import java.time.Duration;

/**
 * OrderSagaWorkflowImpl orchestrates a distributed transaction across three
 * independent microservices (Inventory, Payment, Shipping) using the SAGA
 * pattern:
 *
 *   1. Reserve inventory
 *   2. Charge payment
 *   3. Create shipment
 *
 * If any step fails (after Temporal's built-in retries are exhausted),
 * previously completed steps are undone in reverse order (LIFO) using
 * Temporal's built-in {@link Saga} helper. Because this workflow is itself
 * durable, Temporal guarantees the compensation chain runs to completion
 * even across worker crashes/restarts.
 */
public class OrderSagaWorkflowImpl implements OrderSagaWorkflow {

    private static final Logger log = Workflow.getLogger(OrderSagaWorkflowImpl.class);

    private static final RetryOptions RETRY_OPTIONS = RetryOptions.newBuilder()
            .setInitialInterval(Duration.ofSeconds(1))
            .setBackoffCoefficient(2)
            .setMaximumAttempts(3)
            .build();

    private final OrderActivities activities = Workflow.newActivityStub(
            OrderActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(10))
                    .setRetryOptions(RETRY_OPTIONS)
                    .build());

    // Workflow state exposed via the getStatus query.
    private String status = "STARTED";

    @Override
    public OrderSagaResult placeOrder(PlaceOrderInput input) {
        String orderId = input.getOrderId();

        // Saga tracks compensations LIFO; setParallelCompensation(false)
        // runs them one at a time, in reverse order, mirroring the
        // hand-rolled "compensation stack" you'd write by hand otherwise.
        Saga saga = new Saga(new Saga.Options.Builder().setParallelCompensation(false).build());

        try {
            status = "RESERVING_INVENTORY";
            activities.reserveInventory(orderId, input.getItems(), input.isFailInventory());
            saga.addCompensation(activities::releaseInventory, orderId);

            status = "PROCESSING_PAYMENT";
            String chargeId = activities.processPayment(orderId, input.getAmount(), input.isFailPayment());
            saga.addCompensation(activities::refundPayment, orderId);

            status = "CREATING_SHIPMENT";
            String trackingId = activities.createShipment(orderId, input.getShippingAddress(), input.isFailShipping());
            // Shipment created successfully; nothing further can fail, so
            // no compensation needs to be registered for it.

            status = "COMPLETED";
            return OrderSagaResult.completed(orderId, chargeId, trackingId);

        } catch (Exception e) {
            String failedStep = status;
            log.error("Saga step failed at {}, running compensations for order {}", failedStep, orderId, e);

            status = "COMPENSATING";
            saga.compensate();

            status = "COMPENSATED";
            return OrderSagaResult.compensated(orderId, failedStep);
        }
    }

    @Override
    public String getStatus() {
        return status;
    }
}
