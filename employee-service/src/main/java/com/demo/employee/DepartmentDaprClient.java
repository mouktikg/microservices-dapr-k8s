package com.demo.employee;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

@Component
public class DepartmentDaprClient {

    private final RestClient restClient;
    private final String daprInvokeUrl;

    public DepartmentDaprClient(
            @Value("${dapr.http.port:3500}") String daprHttpPort,
            @Value("${dapr.invoke.read-timeout:12s}") Duration readTimeout) {
        this.restClient = DaprRestClientFactory.create(readTimeout);
        this.daprInvokeUrl = "http://localhost:" + daprHttpPort
                + "/v1.0/invoke/department-service/method/departments";
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getDepartments() {
        return restClient.get()
                .uri(daprInvokeUrl)
                .retrieve()
                .body(Map.class);
    }
}
