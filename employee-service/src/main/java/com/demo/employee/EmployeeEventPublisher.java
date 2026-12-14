package com.demo.employee;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

@Component
public class EmployeeEventPublisher {

    private final RestClient restClient;
    private final String daprHttpPort;

    public EmployeeEventPublisher(
            @Value("${dapr.http.port:3500}") String daprHttpPort,
            @Value("${dapr.publish.read-timeout:20s}") Duration readTimeout) {
        this.restClient = DaprRestClientFactory.create(readTimeout);
        this.daprHttpPort = daprHttpPort;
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
            throw new EventPublishException(
                    "Publishing employee " + event.id() + " failed", e);
        }
    }
}
