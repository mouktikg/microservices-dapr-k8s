
package com.demo.employee;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

import java.util.Map;

@RestController
public class EmployeeController {

    private static final Logger log =
            LoggerFactory.getLogger(EmployeeController.class);

    private final DepartmentDaprClient departmentDaprClient;
    private final EmployeeEventPublisher employeeEventPublisher;
    private final Counter lookups;
    private final Counter fallbacks;

    public EmployeeController(
            DepartmentDaprClient departmentDaprClient,
            EmployeeEventPublisher employeeEventPublisher,
            MeterRegistry registry) {
        this.departmentDaprClient = departmentDaprClient;
        this.employeeEventPublisher = employeeEventPublisher;
        this.lookups = Counter.builder("employee.department.lookups")
                .description("Calls to department-service")
                .tag("result", "success")
                .register(registry);
        this.fallbacks = Counter.builder("employee.department.lookups")
                .description("Calls to department-service")
                .tag("result", "fallback")
                .register(registry);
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
        Map<String, Object> departments = null;

        // Employees are still useful without departments, so don't fail the call
        try {
            departments = departmentDaprClient.getDepartments();
            lookups.increment();
            log.info("Departments received from department-service");
        } catch (RestClientException e) {
            fallbacks.increment();
            log.warn("department-service unavailable, returning employees only: {}",
                    e.getMessage());
        }

        return Map.of(
                "service", "employee-service",
                "employees", getEmployees().get("employees"),
                "departmentsAvailable", departments != null,
                "departmentServiceResponse",
                departments != null ? departments : Map.of()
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

    @PostMapping("/employees/transfers")
    public ResponseEntity<Map<String, Object>> transferEmployee(
            @RequestBody EmployeeTransferredEvent transfer) {

        employeeEventPublisher.publishEmployeeTransferred(transfer);

        return ResponseEntity.accepted().body(
                Map.of(
                        "message", "Employee transfer event published successfully",
                        "transfer", transfer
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
