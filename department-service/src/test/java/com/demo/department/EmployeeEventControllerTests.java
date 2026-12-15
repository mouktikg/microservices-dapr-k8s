package com.demo.department;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({EmployeeEventController.class, EmployeeTransferController.class})
@Import(EventProcessor.class)
class EmployeeEventControllerTests {

    @TestConfiguration
    static class Metrics {
        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MeterRegistry registry;

    @Test
    void validEventSucceeds() throws Exception {
        double before = consumed("employee-events", "accepted");
        send("/events/employees", """
                {"id":3,"name":"Ravi","departmentId":101}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        assertEquals(before + 1, consumed("employee-events", "accepted"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"Ravi\",\"departmentId\":101}",
            "{\"id\":0,\"name\":\"Ravi\",\"departmentId\":101}",
            "{\"id\":\"abc\",\"name\":\"Ravi\",\"departmentId\":101}",
            "{\"id\":3,\"name\":\" \",\"departmentId\":101}",
            "{\"id\":3,\"name\":null,\"departmentId\":101}",
            "{\"id\":3,\"name\":\"Ravi\"}",
            "\"not an object\"",
            "null"
    })
    void invalidEventIsDropped(String data) throws Exception {
        double before = consumed("employee-events", "rejected");
        send("/events/employees", data)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROP"));
        assertEquals(before + 1, consumed("employee-events", "rejected"));
    }

    @Test
    void validTransferSucceeds() throws Exception {
        double before = consumed("employee-transfers", "accepted");
        send("/events/employee-transfers", """
                {"id":3,"fromDepartmentId":101,"toDepartmentId":102}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        assertEquals(before + 1, consumed("employee-transfers", "accepted"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"fromDepartmentId\":101,\"toDepartmentId\":102}",
            "{\"id\":3,\"toDepartmentId\":102}",
            "{\"id\":3,\"fromDepartmentId\":101,\"toDepartmentId\":0}",
            "null"
    })
    void invalidTransferIsDropped(String data) throws Exception {
        double before = consumed("employee-transfers", "rejected");
        send("/events/employee-transfers", data)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROP"));
        assertEquals(before + 1, consumed("employee-transfers", "rejected"));
    }

    @Test
    void nothingIsInFlightAfterProcessing() throws Exception {
        send("/events/employees", """
                {"id":3,"name":"Ravi","departmentId":101}""");
        assertEquals(0, registry.get("employee.events.in.flight").gauge().value());
    }

    private double consumed(String topic, String result) {
        return registry.get("employee.events.consumed")
                .tag("topic", topic).tag("result", result).counter().count();
    }

    private ResultActions send(String path, String data) throws Exception {
        return mockMvc.perform(post(path)
                .contentType("application/cloudevents+json")
                .content("{\"specversion\":\"1.0\",\"id\":\"e1\",\"data\":" + data + "}"));
    }
}
