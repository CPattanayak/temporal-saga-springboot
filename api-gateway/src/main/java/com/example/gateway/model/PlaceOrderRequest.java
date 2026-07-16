package com.example.gateway.model;

import java.util.List;

/** Incoming REST request body for POST /orders */
public class PlaceOrderRequest {
    private String orderId;
    private List<OrderItem> items;
    private Double amount;
    private String shippingAddress;
    private boolean failInventory;
    private boolean failPayment;
    private boolean failShipping;

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }
    public Double getAmount() { return amount; }
    public void setAmount(Double amount) { this.amount = amount; }
    public String getShippingAddress() { return shippingAddress; }
    public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }
    public boolean isFailInventory() { return failInventory; }
    public void setFailInventory(boolean failInventory) { this.failInventory = failInventory; }
    public boolean isFailPayment() { return failPayment; }
    public void setFailPayment(boolean failPayment) { this.failPayment = failPayment; }
    public boolean isFailShipping() { return failShipping; }
    public void setFailShipping(boolean failShipping) { this.failShipping = failShipping; }
}
