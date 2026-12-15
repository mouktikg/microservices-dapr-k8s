package com.demo.employee;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the service against a fake Dapr sidecar that can fail or hang. */
@SpringBootTest(properties = {
        "dapr.invoke.read-timeout=500ms",
        "dapr.publish.read-timeout=500ms"
})
@AutoConfigureMockMvc
class EmployeeResiliencyTests {

    private static final ExecutorService executor = Executors.newCachedThreadPool();
    private static final HttpServer sidecar = startSidecar();

    private static volatile int sidecarStatus;
    private static volatile long sidecarDelayMs;
    private static volatile String sidecarLastPath;
    private static volatile String sidecarLastQuery;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry registry;

    @DynamicPropertySource
    static void sidecarPort(DynamicPropertyRegistry registry) {
        registry.add("dapr.http.port", () -> sidecar.getAddress().getPort());
    }

    @BeforeEach
    void healthySidecar() {
        sidecarStatus = 200;
        sidecarDelayMs = 0;
    }

    @AfterAll
    static void stopSidecar() {
        sidecar.stop(0);
        executor.shutdownNow();
    }

    @Test
    void publishSucceeds() throws Exception {
        double before = published("employee-events", "success");
        createEmployee().andExpect(status().isAccepted());
        assertEquals(before + 1, published("employee-events", "success"));
        assertEquals("metadata.partitionKey=3", sidecarLastQuery);
    }

    @Test
    void publishFailureReturns503() throws Exception {
        double before = published("employee-events", "failure");
        sidecarStatus = 500;
        createEmployee().andExpect(status().isServiceUnavailable());
        assertEquals(before + 1, published("employee-events", "failure"));
    }

    @Test
    void publishTimeoutReturns503() throws Exception {
        sidecarDelayMs = 2000;
        createEmployee().andExpect(status().isServiceUnavailable());
    }

    @Test
    void transferIsPublishedToItsOwnTopic() throws Exception {
        double before = published("employee-transfers", "success");
        transferEmployee().andExpect(status().isAccepted());
        assertEquals(before + 1, published("employee-transfers", "success"));
        assertEquals("/v1.0/publish/employee-kafka-pubsub/employee-transfers",
                sidecarLastPath);
        assertEquals("metadata.partitionKey=3", sidecarLastQuery);
    }

    @Test
    void transferPublishFailureReturns503() throws Exception {
        double before = published("employee-transfers", "failure");
        sidecarStatus = 500;
        transferEmployee().andExpect(status().isServiceUnavailable());
        assertEquals(before + 1, published("employee-transfers", "failure"));
    }

    @Test
    void departmentsAreIncludedWhenAvailable() throws Exception {
        mockMvc.perform(get("/employees/department"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departmentsAvailable").value(true))
                .andExpect(jsonPath("$.departmentServiceResponse.service")
                        .value("department-service"));
    }

    @Test
    void employeesAreReturnedWhenDepartmentServiceFails() throws Exception {
        double before = count("employee.department.lookups", "fallback");
        sidecarStatus = 500;
        expectEmployeesOnly();
        assertEquals(before + 1, count("employee.department.lookups", "fallback"));
    }

    @Test
    void employeesAreReturnedWhenDepartmentServiceHangs() throws Exception {
        sidecarDelayMs = 2000;
        expectEmployeesOnly();
    }

    private double published(String topic, String result) {
        return registry.get("employee.events.published")
                .tag("topic", topic).tag("result", result).counter().count();
    }

    private double count(String metric, String result) {
        return registry.get(metric).tag("result", result).counter().count();
    }

    private void expectEmployeesOnly() throws Exception {
        mockMvc.perform(get("/employees/department"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employees.length()").value(2))
                .andExpect(jsonPath("$.departmentsAvailable").value(false))
                .andExpect(jsonPath("$.departmentServiceResponse").isEmpty());
    }

    private ResultActions createEmployee() throws Exception {
        return mockMvc.perform(post("/employees")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id":3,"name":"Ravi","departmentId":101}"""));
    }

    private ResultActions transferEmployee() throws Exception {
        return mockMvc.perform(post("/employees/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id":3,"fromDepartmentId":101,"toDepartmentId":102}"""));
    }

    private static HttpServer startSidecar() {
        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                try (exchange) {
                    sidecarLastPath = exchange.getRequestURI().getPath();
                    sidecarLastQuery = exchange.getRequestURI().getQuery();
                    exchange.getRequestBody().readAllBytes();
                    Thread.sleep(sidecarDelayMs);
                    byte[] body = "{\"service\":\"department-service\"}"
                            .getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(sidecarStatus, body.length);
                    exchange.getResponseBody().write(body);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
