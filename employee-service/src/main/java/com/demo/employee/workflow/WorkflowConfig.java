package com.demo.employee.workflow;

import io.dapr.workflows.client.DaprWorkflowClient;
import io.dapr.workflows.runtime.WorkflowRuntime;
import io.dapr.workflows.runtime.WorkflowRuntimeBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WorkflowConfig {

    // Starts, queries and raises events on workflows through the sidecar's gRPC
    // port (DAPR_GRPC_PORT). The channel connects lazily on the first call.
    @Bean(destroyMethod = "close")
    public DaprWorkflowClient daprWorkflowClient() {
        return new DaprWorkflowClient();
    }

    // The worker that runs workflow and activity code when the sidecar hands
    // it work. Off in tests (dapr.workflow.enabled=false): there is no sidecar.
    @Bean
    @ConditionalOnProperty(name = "dapr.workflow.enabled", matchIfMissing = true)
    public SmartLifecycle workflowRuntime(
            ValidateDepartmentActivity validateDepartment,
            PublishEmployeeCreatedActivity publishEmployeeCreated) {
        return new WorkflowRuntimeLifecycle(validateDepartment, publishEmployeeCreated);
    }

    static class WorkflowRuntimeLifecycle implements SmartLifecycle {

        private static final Logger log =
                LoggerFactory.getLogger(WorkflowRuntimeLifecycle.class);

        private final ValidateDepartmentActivity validateDepartment;
        private final PublishEmployeeCreatedActivity publishEmployeeCreated;
        private volatile WorkflowRuntime runtime;

        WorkflowRuntimeLifecycle(ValidateDepartmentActivity validateDepartment,
                                 PublishEmployeeCreatedActivity publishEmployeeCreated) {
            this.validateDepartment = validateDepartment;
            this.publishEmployeeCreated = publishEmployeeCreated;
        }

        @Override
        public void start() {
            // Activities are registered as Spring beans so they can use the
            // app's clients. Names are fixed so the workflow can call them by name.
            runtime = new WorkflowRuntimeBuilder()
                    .registerWorkflow(EmployeeOnboardingWorkflow.class)
                    .registerActivity(ValidateDepartmentActivity.NAME, validateDepartment)
                    .registerActivity(PublishEmployeeCreatedActivity.NAME, publishEmployeeCreated)
                    .build();
            runtime.start(false);
            log.info("Dapr workflow runtime started");
        }

        @Override
        public void stop() {
            WorkflowRuntime current = runtime;
            runtime = null;
            if (current != null) {
                current.close();
            }
        }

        @Override
        public boolean isRunning() {
            return runtime != null;
        }
    }
}
