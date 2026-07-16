package com.example.saga.model;

import java.io.Serializable;
import java.util.List;

public class PlaceOrderInput implements Serializable {
    private String orderId;
    private List<OrderItem> items;
    private double amount;
    private String shippingAddress;

    // Flags below let you force a step to fail, to demonstrate compensation
    private boolean failInventory;
    private boolean failPayment;
    private boolean failShipping;

    public PlaceOrderInput() {}

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public List<OrderItem> getItems() { return items; }
    public void setItems(List<OrderItem> items) { this.items = items; }

    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }

    public String getShippingAddress() { return shippingAddress; }
    public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }

    public boolean isFailInventory() { return failInventory; }
    public void setFailInventory(boolean failInventory) { this.failInventory = failInventory; }

    public boolean isFailPayment() { return failPayment; }
    public void setFailPayment(boolean failPayment) { this.failPayment = failPayment; }

    public boolean isFailShipping() { return failShipping; }
    public void setFailShipping(boolean failShipping) { this.failShipping = failShipping; }
}
