
package com.demo.department;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class DepartmentController {

    private static final Logger log =
            LoggerFactory.getLogger(DepartmentController.class);

    @GetMapping("/departments")
    public Map<String, Object> getDepartments() {
        return Map.of(
                "service", "department-service",
                "departments", new Object[] {
                        Map.of("id", 101, "name", "Engineering"),
                        Map.of("id", 102, "name", "Human Resources")
                }
        );
    }

    @GetMapping("/departments/health")
    public Map<String, String> health() {
        return Map.of(
                "status", "UP",
                "service", "department-service"
        );
    }

    // Receives employee events through Dapr Pub/Sub
    @PostMapping("/events/employees")
    public ResponseEntity<Void> handleEmployeeEvent(
            @RequestBody JsonNode event) {

        // Dapr delivers a CloudEvent envelope by default
        JsonNode employeeData = event.path("data");

        int id = employeeData.path("id").asInt();
        String name = employeeData.path("name").asText();
        int departmentId = employeeData.path("departmentId").asInt();

        log.info(
                "Employee event received: id={}, name={}, departmentId={}",
                id, name, departmentId
        );

        return ResponseEntity.ok().build();
    }
}
