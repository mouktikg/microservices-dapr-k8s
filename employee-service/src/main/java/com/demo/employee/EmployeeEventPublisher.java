package com.demo.employee;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class EmployeeEventPublisher {

    private final RestClient restClient;
    private final String daprHttpPort;

    public EmployeeEventPublisher(
            @Value("${dapr.http.port:3500}") String daprHttpPort) {
        this.restClient = RestClient.create();
        this.daprHttpPort = daprHttpPort;
    }

    public void publishEmployeeCreated(EmployeeCreatedEvent event) {

        restClient.post()
                .uri("http://localhost:" + daprHttpPort
                        + "/v1.0/publish/employee-kafka-pubsub/employee-events")
                .contentType(MediaType.APPLICATION_JSON)
                .body(event)
                .retrieve()
                .toBodilessEntity();
    }
}
