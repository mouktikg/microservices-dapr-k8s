package com.demo.employee.workflow;

/** Body of the external "approval" event a manager raises on a running workflow. */
public record ApprovalDecision(
        boolean approved,
        String approver,
        String comment
) {
}
