package com.demo.employee;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "dapr.workflow.enabled=false")
class EmployeeServiceApplicationTests {

    @Test
    void contextLoads() {
    }

    @Test
    void sampleTest() {
        assert 2 + 2 == 4;
    }
}
