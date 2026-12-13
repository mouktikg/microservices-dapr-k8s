package com.demo.employee;

public record EmployeeCreatedEvent(
        int id,
        String name,
        int departmentId
) {
}
