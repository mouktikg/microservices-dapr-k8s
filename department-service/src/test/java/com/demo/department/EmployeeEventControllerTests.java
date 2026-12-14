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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EmployeeEventController.class)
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
        double before = consumed("accepted");
        send("/events/employees", """
                {"id":3,"name":"Ravi","departmentId":101}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        assertEquals(before + 1, consumed("accepted"));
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
        double before = consumed("rejected");
        send("/events/employees", data)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROP"));
        assertEquals(before + 1, consumed("rejected"));
    }

    private double consumed(String result) {
        return registry.get("employee.events.consumed")
                .tag("result", result).counter().count();
    }

    private ResultActions send(String path, String data) throws Exception {
        return mockMvc.perform(post(path)
                .contentType("application/cloudevents+json")
                .content("{\"specversion\":\"1.0\",\"id\":\"e1\",\"data\":" + data + "}"));
    }
}
