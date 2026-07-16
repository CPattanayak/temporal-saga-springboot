package com.example.saga.workflow;

import com.example.saga.model.OrderSagaResult;
import com.example.saga.model.PlaceOrderInput;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface OrderSagaWorkflow {

    @WorkflowMethod
    OrderSagaResult placeOrder(PlaceOrderInput input);

    /** Lets callers poll saga progress without waiting for completion. */
    @QueryMethod
    String getStatus();
}
