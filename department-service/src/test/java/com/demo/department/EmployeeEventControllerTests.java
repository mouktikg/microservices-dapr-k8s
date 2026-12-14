package com.demo.department;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EmployeeEventController.class)
class EmployeeEventControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void validEventSucceeds() throws Exception {
        send("/events/employees", """
                {"id":3,"name":"Ravi","departmentId":101}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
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
        send("/events/employees", data)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROP"));
    }

    private ResultActions send(String path, String data) throws Exception {
        return mockMvc.perform(post(path)
                .contentType("application/cloudevents+json")
                .content("{\"specversion\":\"1.0\",\"id\":\"e1\",\"data\":" + data + "}"));
    }
}
