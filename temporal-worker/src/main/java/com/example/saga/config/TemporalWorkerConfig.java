package com.example.saga.config;

import com.example.saga.activities.OrderActivities;
import com.example.saga.workflow.OrderSagaWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TemporalWorkerConfig {

    @Value("${temporal.address}")
    private String temporalAddress;

    @Value("${temporal.namespace}")
    private String namespace;

    @Value("${temporal.task-queue}")
    private String taskQueue;

    @Bean
    public WorkflowServiceStubs workflowServiceStubs() {
        return WorkflowServiceStubs.newServiceStubs(
                WorkflowServiceStubsOptions.newBuilder()
                        .setTarget(temporalAddress)
                        .build());
    }

    @Bean
    public WorkflowClient workflowClient(WorkflowServiceStubs serviceStubs) {
        return WorkflowClient.newInstance(serviceStubs,
                io.temporal.client.WorkflowClientOptions.newBuilder()
                        .setNamespace(namespace)
                        .build());
    }

    @Bean
    public WorkerFactory workerFactory(WorkflowClient client, OrderActivities orderActivities) {
        WorkerFactory factory = WorkerFactory.newInstance(client);
        Worker worker = factory.newWorker(taskQueue);
        worker.registerWorkflowImplementationTypes(OrderSagaWorkflowImpl.class);
        worker.registerActivitiesImplementations(orderActivities);
        return factory;
    }

    // Starting the factory has to happen after all beans (including the
    // OrderActivities implementation) are constructed, so we do it in a
    // @PostConstruct on a small starter bean rather than inside the
    // WorkerFactory @Bean method itself.
    @Bean
    public TemporalWorkerStarter temporalWorkerStarter(WorkerFactory workerFactory) {
        return new TemporalWorkerStarter(workerFactory);
    }

    public static class TemporalWorkerStarter {
        private final WorkerFactory workerFactory;

        public TemporalWorkerStarter(WorkerFactory workerFactory) {
            this.workerFactory = workerFactory;
        }

        @PostConstruct
        public void start() {
            workerFactory.start();
            System.out.println("[temporal-worker] started, polling task queue");
        }
    }
}
