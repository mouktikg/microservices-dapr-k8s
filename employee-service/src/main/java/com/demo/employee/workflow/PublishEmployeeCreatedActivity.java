package com.demo.employee.workflow;

import com.demo.employee.EmployeeCreatedEvent;
import com.demo.employee.EmployeeEventPublisher;
import io.dapr.workflows.WorkflowActivity;
import io.dapr.workflows.WorkflowActivityContext;
import org.springframework.stereotype.Component;

/**
 * Publishes employee-created to Kafka with the same publisher POST /employees
 * uses. Activities run at least once, so after a crash right after publishing
 * the event can be sent twice: department-service must tolerate duplicates.
 */
@Component
public class PublishEmployeeCreatedActivity implements WorkflowActivity {

    public static final String NAME = "PublishEmployeeCreated";

    private final EmployeeEventPublisher publisher;

    public PublishEmployeeCreatedActivity(EmployeeEventPublisher publisher) {
        this.publisher = publisher;
    }

    @Override
    public Object run(WorkflowActivityContext ctx) {
        publisher.publishEmployeeCreated(ctx.getInput(EmployeeCreatedEvent.class));
        return null;
    }
}
