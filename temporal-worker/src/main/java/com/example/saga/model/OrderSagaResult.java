package com.example.saga.model;

import java.io.Serializable;

public class OrderSagaResult implements Serializable {
    private String orderId;
    private String status; // COMPLETED | COMPENSATED
    private String failedStep;
    private String trackingId;
    private String chargeId;

    public OrderSagaResult() {}

    public static OrderSagaResult completed(String orderId, String chargeId, String trackingId) {
        OrderSagaResult r = new OrderSagaResult();
        r.orderId = orderId;
        r.status = "COMPLETED";
        r.chargeId = chargeId;
        r.trackingId = trackingId;
        return r;
    }

    public static OrderSagaResult compensated(String orderId, String failedStep) {
        OrderSagaResult r = new OrderSagaResult();
        r.orderId = orderId;
        r.status = "COMPENSATED";
        r.failedStep = failedStep;
        return r;
    }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getFailedStep() { return failedStep; }
    public void setFailedStep(String failedStep) { this.failedStep = failedStep; }
    public String getTrackingId() { return trackingId; }
    public void setTrackingId(String trackingId) { this.trackingId = trackingId; }
    public String getChargeId() { return chargeId; }
    public void setChargeId(String chargeId) { this.chargeId = chargeId; }
}
