
package com.demo.employee;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class EmployeeController {

    private final DepartmentDaprClient departmentDaprClient;
    private final EmployeeEventPublisher employeeEventPublisher;

    public EmployeeController(
            DepartmentDaprClient departmentDaprClient,
            EmployeeEventPublisher employeeEventPublisher) {
        this.departmentDaprClient = departmentDaprClient;
        this.employeeEventPublisher = employeeEventPublisher;
    }

    @GetMapping("/employees")
    public Map<String, Object> getEmployees() {
        return Map.of(
                "service", "employee-service",
                "employees", new Object[]{
                        Map.of("id", 1, "name", "Amrit", "departmentId", 101),
                        Map.of("id", 2, "name", "Priya", "departmentId", 102)
                }
        );
    }

    // Existing synchronous Dapr invocation
    @GetMapping("/employees/department")
    public Map<String, Object> getEmployeesWithDepartments() {
        Map<String, Object> departments =
                departmentDaprClient.getDepartments();

        return Map.of(
                "service", "employee-service",
                "employees", getEmployees().get("employees"),
                "departmentServiceResponse", departments
        );
    }

    // New asynchronous event publishing
    @PostMapping("/employees")
    public ResponseEntity<Map<String, Object>> createEmployee(
            @RequestBody EmployeeCreatedEvent employee) {

        employeeEventPublisher.publishEmployeeCreated(employee);

        return ResponseEntity.accepted().body(
                Map.of(
                        "message", "Employee event published successfully",
                        "employee", employee
                )
        );
    }

    @GetMapping("/employees/health")
    public Map<String, String> health() {
        return Map.of(
                "status", "UP",
                "service", "employee-service"
        );
    }
}
