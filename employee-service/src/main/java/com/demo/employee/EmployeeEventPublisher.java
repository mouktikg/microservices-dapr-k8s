package com.demo.employee;

import io.dapr.client.DaprClient;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class EmployeeEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeEventPublisher.class);

    private static final String CREATED_TOPIC = "employee-events";
    private static final String TRANSFERRED_TOPIC = "employee-transfers";
    static final String PUBSUB = "employee-kafka-pubsub";

    private final DaprClient dapr;
    private final Duration timeout;
    private final MeterRegistry registry;

    public EmployeeEventPublisher(
            DaprClient dapr,
            @Value("${dapr.publish.timeout:20s}") Duration timeout,
            MeterRegistry registry) {
        this.dapr = dapr;
        this.timeout = timeout;
        this.registry = registry;

        // Register up front so the counters show as 0 before the first event
        for (String topic : List.of(CREATED_TOPIC, TRANSFERRED_TOPIC)) {
            counter(topic, "success");
            counter(topic, "failure");
        }
    }

    public void publishEmployeeCreated(EmployeeCreatedEvent event) {
        publish(CREATED_TOPIC, event.id(), event);
        log.info("Employee event published: id={}, departmentId={}",
                event.id(), event.departmentId());
    }

    public void publishEmployeeTransferred(EmployeeTransferredEvent event) {
        publish(TRANSFERRED_TOPIC, event.id(), event);
        log.info("Employee transfer published: id={}, fromDepartmentId={}, toDepartmentId={}",
                event.id(), event.fromDepartmentId(), event.toDepartmentId());
    }

    // The employee ID is the Kafka key, so all events for one employee go to the
    // same partition and are consumed in the order they were published
    private void publish(String topic, int employeeId, Object event) {
        try {
            // The SDK sends the event as JSON
            dapr.publishEvent(PUBSUB, topic, event,
                            Map.of("partitionKey", String.valueOf(employeeId)))
                    .timeout(timeout)
                    .block();
        } catch (RuntimeException e) {
            counter(topic, "failure").increment();
            throw new EventPublishException(
                    "Publishing employee " + employeeId + " to " + topic + " failed", e);
        }

        counter(topic, "success").increment();
    }

    private Counter counter(String topic, String result) {
        return Counter.builder("employee.events.published")
                .description("Employee events sent to Kafka")
                .tag("topic", topic)
                .tag("result", result)
                .register(registry);
    }
}
