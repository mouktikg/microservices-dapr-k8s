package com.demo.employee.workflow;

import com.demo.employee.EmployeeCreatedEvent;

/**
 * Workflow input. The approval timeout travels with the input (instead of being
 * read from Spring config inside the workflow) so a replay always sees the same
 * value. Seconds rather than Duration keep it plain JSON for the SDK serializer.
 */
public record OnboardingInput(
        EmployeeCreatedEvent employee,
        long approvalTimeoutSeconds
) {
}
