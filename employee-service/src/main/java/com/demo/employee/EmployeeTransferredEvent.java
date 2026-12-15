package com.demo.employee;

public record EmployeeTransferredEvent(
        int id,
        int fromDepartmentId,
        int toDepartmentId
) {
}
