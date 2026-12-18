package com.demo.employee;

import com.sun.net.httpserver.HttpServer;
import io.dapr.client.DaprClient;
import io.dapr.client.DaprClientBuilder;
import io.dapr.config.Properties;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs the service against a mocked Dapr client that can fail or hang.
 * Publishing is mocked. Service invocation is plain HTTP, so it goes to a
 * fake sidecar through a real SDK client pointed at the fake's port.
 */
@SpringBootTest(properties = {
        "dapr.invoke.timeout=500ms",
        "dapr.publish.timeout=500ms",
        "dapr.workflow.enabled=false"
})
@AutoConfigureMockMvc
class EmployeeResiliencyTests {

    private static final ExecutorService executor = Executors.newCachedThreadPool();
    private static final HttpServer sidecar = startSidecar();
    private static final DaprClient realClient = new DaprClientBuilder()
            .withPropertyOverride(Properties.HTTP_PORT,
                    String.valueOf(sidecar.getAddress().getPort()))
            .build();

    private static volatile int sidecarStatus;
    private static volatile long sidecarDelayMs;
    private static volatile String sidecarLastPath;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry registry;

    @MockitoBean
    private DaprClient dapr;

    @BeforeEach
    void healthySidecar() {
        sidecarStatus = 200;
        sidecarDelayMs = 0;
        publishAnswers(Mono.empty());
        doAnswer(call -> realClient.invokeHttpClient(call.getArgument(0)))
                .when(dapr).invokeHttpClient(any());
    }

    @AfterAll
    static void stopSidecar() throws Exception {
        realClient.close();
        sidecar.stop(0);
        executor.shutdownNow();
    }

    @Test
    void publishSucceeds() throws Exception {
        double before = published("employee-events", "success");
        createEmployee().andExpect(status().isAccepted());
        assertEquals(before + 1, published("employee-events", "success"));
        verify(dapr).publishEvent(eq(EmployeeEventPublisher.PUBSUB), eq("employee-events"),
                any(), eq(Map.of("partitionKey", "3")));
    }

    @Test
    void publishFailureReturns503() throws Exception {
        double before = published("employee-events", "failure");
        publishAnswers(Mono.error(new IllegalStateException("broker down")));
        createEmployee().andExpect(status().isServiceUnavailable());
        assertEquals(before + 1, published("employee-events", "failure"));
    }

    @Test
    void publishTimeoutReturns503() throws Exception {
        publishAnswers(Mono.never());
        createEmployee().andExpect(status().isServiceUnavailable());
    }

    @Test
    void transferIsPublishedToItsOwnTopic() throws Exception {
        double before = published("employee-transfers", "success");
        transferEmployee().andExpect(status().isAccepted());
        assertEquals(before + 1, published("employee-transfers", "success"));
        verify(dapr).publishEvent(eq(EmployeeEventPublisher.PUBSUB), eq("employee-transfers"),
                any(), eq(Map.of("partitionKey", "3")));
    }

    @Test
    void transferPublishFailureReturns503() throws Exception {
        double before = published("employee-transfers", "failure");
        publishAnswers(Mono.error(new IllegalStateException("broker down")));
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
        assertEquals("/v1.0/invoke/department-service/method/departments",
                sidecarLastPath);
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

    private void publishAnswers(Mono<Void> answer) {
        doReturn(answer).when(dapr).publishEvent(any(), any(), any(), anyMap());
    }

    private static HttpServer startSidecar() {
        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress("localhost", 0), 0);
            server.setExecutor(executor);
            server.createContext("/", exchange -> {
                try (exchange) {
                    sidecarLastPath = exchange.getRequestURI().getPath();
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
}
