package com.demo.department;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class DepartmentController {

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
        return Map.of("status", "UP", "service", "department-service");
    }
}
