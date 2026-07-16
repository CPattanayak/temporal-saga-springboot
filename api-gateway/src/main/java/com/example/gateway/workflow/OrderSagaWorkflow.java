package com.example.gateway.workflow;

import com.example.gateway.model.OrderSagaResult;
import com.example.gateway.model.PlaceOrderInput;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Client-side copy of the workflow interface defined in the temporal-worker
 * module. Only the interface (never the implementation) needs to be
 * available wherever you want a typed WorkflowStub — in a larger project
 * you'd usually pull this from a small shared "saga-api" library instead
 * of duplicating it, but keeping each service independently deployable
 * (mirroring the Node.js version of this demo) is fine for a sample.
 */
@WorkflowInterface
public interface OrderSagaWorkflow {

    @WorkflowMethod
    OrderSagaResult placeOrder(PlaceOrderInput input);

    @QueryMethod
    String getStatus();
}
