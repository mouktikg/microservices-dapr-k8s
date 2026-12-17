package com.demo.employee;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dapr.client.DaprClient;
import io.dapr.client.DaprInvokeHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

/**
 * Calls department-service through Dapr service invocation.
 *
 * The SDK's invokeHttpClient gives a Java HttpClient that already points at
 * this pod's sidecar, at /v1.0/invoke/department-service/method/, so only the
 * method path is given here. (The older invokeMethod is deprecated.)
 */
@Component
public class DepartmentDaprClient {

    private static final String APP_ID = "department-service";
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {
    };

    private final DaprClient dapr;
    private final ObjectMapper objectMapper;
    private final Duration timeout;

    public DepartmentDaprClient(
            DaprClient dapr,
            ObjectMapper objectMapper,
            @Value("${dapr.invoke.timeout:12s}") Duration timeout) {
        this.dapr = dapr;
        this.objectMapper = objectMapper;
        this.timeout = timeout;
    }

    /**
     * GET /departments on department-service. Throws DepartmentUnavailableException
     * when the call fails, gets an error status or takes longer than the timeout.
     */
    public Map<String, Object> getDepartments() {
        DaprInvokeHttpClient client = dapr.invokeHttpClient(APP_ID);
        HttpRequest request = client.newRequestBuilder("departments")
                .timeout(timeout)
                .GET()
                .build();

        try {
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new DepartmentUnavailableException(
                        APP_ID + " answered " + response.statusCode(), null);
            }
            return objectMapper.readValue(response.body(), MAP);
        } catch (IOException e) {
            // Also covers timeouts (HttpTimeoutException) and bad JSON
            throw new DepartmentUnavailableException("Calling " + APP_ID + " failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DepartmentUnavailableException("Interrupted calling " + APP_ID, e);
        }
    }
}
