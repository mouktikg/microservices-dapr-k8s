package com.demo.employee;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class EmployeeController {

    private final DepartmentDaprClient departmentDaprClient;

    public EmployeeController(DepartmentDaprClient departmentDaprClient) {
        this.departmentDaprClient = departmentDaprClient;
    }

    @GetMapping("/employees")
    public Map<String, Object> getEmployees() {
        return Map.of(
                "service", "employee-service",
                "employees", new Object[] {
                        Map.of("id", 1, "name", "Amrit", "departmentId", 101),
                        Map.of("id", 2, "name", "Priya", "departmentId", 102)
                }
        );
    }

    // Employee Service -> local Dapr sidecar -> Department Service
    @GetMapping("/employees/department")
    public Map<String, Object> getEmployeesWithDepartments() {
        Map<String, Object> departments = departmentDaprClient.getDepartments();
        return Map.of(
                "service", "employee-service",
                "employees", getEmployees().get("employees"),
                "departmentServiceResponse", departments
        );
    }

    @GetMapping("/employees/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "employee-service");
    }
}
