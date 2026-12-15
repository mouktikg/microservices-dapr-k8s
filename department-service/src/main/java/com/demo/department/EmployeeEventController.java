package com.demo.department;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static com.demo.department.EventProcessor.isPositiveInt;

/** Receives new employees from the employee-events topic. */
@RestController
public class EmployeeEventController {

    static final String TOPIC = "employee-events";

    private final EventProcessor processor;

    public EmployeeEventController(EventProcessor processor) {
        this.processor = processor;
        processor.registerTopic(TOPIC);
    }

    @PostMapping("/events/employees")
    public Map<String, String> handleEmployeeEvent(@RequestBody JsonNode event) {
        return processor.process(TOPIC, event,
                EmployeeEventController::isValid,
                employee -> "id=" + employee.path("id").asInt()
                        + ", name=" + employee.path("name").asText()
                        + ", departmentId=" + employee.path("departmentId").asInt());
    }

    private static boolean isValid(JsonNode employee) {
        return isPositiveInt(employee.path("id"))
                && employee.path("name").isTextual()
                && !employee.path("name").asText().isBlank()
                && isPositiveInt(employee.path("departmentId"));
    }
}
