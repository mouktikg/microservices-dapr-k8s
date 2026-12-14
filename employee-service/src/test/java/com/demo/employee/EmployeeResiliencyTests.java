package com.demo.employee;

import com.sun.net.httpserver.HttpServer;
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

    @Autowired
    private MockMvc mockMvc;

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
        createEmployee().andExpect(status().isAccepted());
    }

    @Test
    void publishFailureReturns503() throws Exception {
        sidecarStatus = 500;
        createEmployee().andExpect(status().isServiceUnavailable());
    }

    @Test
    void publishTimeoutReturns503() throws Exception {
        sidecarDelayMs = 2000;
        createEmployee().andExpect(status().isServiceUnavailable());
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
        sidecarStatus = 500;
        expectEmployeesOnly();
    }

    @Test
    void employeesAreReturnedWhenDepartmentServiceHangs() throws Exception {
        sidecarDelayMs = 2000;
        expectEmployeesOnly();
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

    private static HttpServer startSidecar() {
        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                try (exchange) {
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
