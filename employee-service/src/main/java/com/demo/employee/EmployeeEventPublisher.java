package com.demo.employee;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;

@Component
public class EmployeeEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeEventPublisher.class);

    private static final String CREATED_TOPIC = "employee-events";
    private static final String TRANSFERRED_TOPIC = "employee-transfers";

    private final RestClient restClient;
    private final String publishUrl;
    private final MeterRegistry registry;

    public EmployeeEventPublisher(
            @Value("${dapr.http.port:3500}") String daprHttpPort,
            @Value("${dapr.publish.read-timeout:20s}") Duration readTimeout,
            MeterRegistry registry) {
        this.restClient = DaprRestClientFactory.create(readTimeout);
        this.publishUrl = "http://localhost:" + daprHttpPort
                + "/v1.0/publish/employee-kafka-pubsub/";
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
            restClient.post()
                    .uri(publishUrl + topic + "?metadata.partitionKey=" + employeeId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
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
