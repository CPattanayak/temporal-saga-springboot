package com.example.gateway.controller;

import com.example.gateway.model.OrderItem;
import com.example.gateway.model.OrderSagaResult;
import com.example.gateway.model.PlaceOrderInput;
import com.example.gateway.model.PlaceOrderRequest;
import com.example.gateway.workflow.OrderSagaWorkflow;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController

public class OrderController {

    private static final String TASK_QUEUE = "order-saga-queue";

    private final WorkflowClient workflowClient;

    public OrderController(WorkflowClient workflowClient) {
        this.workflowClient = workflowClient;
    }

    @GetMapping("/health")
//    @Operation(summary = "Health check (unauthenticated)")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /**
     * Start a new order saga.
     * Body: { items, amount, shippingAddress, failInventory?, failPayment?, failShipping? }
     */
    @PostMapping("/orders")
//    @Operation(summary = "Start a new order saga", security = @SecurityRequirement(name = "keycloak-oauth2"))
    public ResponseEntity<?> placeOrder(@RequestBody PlaceOrderRequest req) {
        String orderId = req.getOrderId() != null ? req.getOrderId() : "order-" + UUID.randomUUID();

        PlaceOrderInput input = new PlaceOrderInput();
        input.setOrderId(orderId);
        input.setItems(req.getItems() != null ? req.getItems() : List.of(new OrderItem("WIDGET-1", 1)));
        input.setAmount(req.getAmount() != null ? req.getAmount() : 49.99);
        input.setShippingAddress(req.getShippingAddress() != null ? req.getShippingAddress() : "123 Main St");
        input.setFailInventory(req.isFailInventory());
        input.setFailPayment(req.isFailPayment());
        input.setFailShipping(req.isFailShipping());

        WorkflowOptions options = WorkflowOptions.newBuilder()
                .setTaskQueue(TASK_QUEUE)
                .setWorkflowId(orderId)
                .build();

        OrderSagaWorkflow workflow = workflowClient.newWorkflowStub(OrderSagaWorkflow.class, options);

        // Start asynchronously; we don't want the HTTP request to block
        // until the whole saga (including any compensation) finishes.
        WorkflowClient.start(workflow::placeOrder, input);

        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "orderId", orderId,
                "workflowId", orderId,
                "message", "Order saga started"
        ));
    }

    /** Poll current progress of the saga (via a workflow query). */
    @GetMapping("/orders/{orderId}/status")
//    @Operation(summary = "Poll saga progress", security = @SecurityRequirement(name = "keycloak-oauth2"))
    public ResponseEntity<?> getStatus(@PathVariable String orderId) {
        try {
            OrderSagaWorkflow workflow = workflowClient.newWorkflowStub(OrderSagaWorkflow.class, orderId);
            String status = workflow.getStatus();
            return ResponseEntity.ok(Map.of("orderId", orderId, "status", status));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Order/workflow not found or not yet queryable"));
        }
    }

    /** Block until the saga finishes and return its final result. */
    @GetMapping("/orders/{orderId}/result")
//    @Operation(summary = "Wait for and return the saga's final result", security = @SecurityRequirement(name = "keycloak-oauth2"))
    public ResponseEntity<?> getResult(@PathVariable String orderId) {
        try {
            WorkflowStub untyped = workflowClient.newUntypedWorkflowStub(orderId);
            OrderSagaResult result = untyped.getResult(OrderSagaResult.class);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", e.getMessage()));
        }
    }
}
