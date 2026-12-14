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

@Component
public class EmployeeEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeEventPublisher.class);

    private final RestClient restClient;
    private final String daprHttpPort;
    private final Counter published;
    private final Counter failed;

    public EmployeeEventPublisher(
            @Value("${dapr.http.port:3500}") String daprHttpPort,
            @Value("${dapr.publish.read-timeout:20s}") Duration readTimeout,
            MeterRegistry registry) {
        this.restClient = DaprRestClientFactory.create(readTimeout);
        this.daprHttpPort = daprHttpPort;
        this.published = Counter.builder("employee.events.published")
                .description("Employee events sent to Kafka")
                .tag("result", "success")
                .register(registry);
        this.failed = Counter.builder("employee.events.published")
                .description("Employee events sent to Kafka")
                .tag("result", "failure")
                .register(registry);
    }

    public void publishEmployeeCreated(EmployeeCreatedEvent event) {

        try {
            restClient.post()
                    .uri("http://localhost:" + daprHttpPort
                            + "/v1.0/publish/employee-kafka-pubsub/employee-events")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            failed.increment();
            throw new EventPublishException(
                    "Publishing employee " + event.id() + " failed", e);
        }

        published.increment();
        log.info("Employee event published: id={}, departmentId={}",
                event.id(), event.departmentId());
    }
}
