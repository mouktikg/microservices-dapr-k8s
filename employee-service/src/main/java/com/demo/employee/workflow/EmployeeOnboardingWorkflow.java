package com.demo.employee.workflow;

import io.dapr.durabletask.TaskCanceledException;
import io.dapr.workflows.Workflow;
import io.dapr.workflows.WorkflowContext;
import io.dapr.workflows.WorkflowStub;
import io.dapr.workflows.WorkflowTaskOptions;
import io.dapr.workflows.WorkflowTaskRetryPolicy;

import java.time.Duration;

/**
 * Onboards an employee in three durable steps:
 * <ol>
 *   <li>check that the department exists in department-service,</li>
 *   <li>wait for a manager's approval event (or time out),</li>
 *   <li>publish the employee-created event to Kafka.</li>
 * </ol>
 *
 * Dapr saves the history of every step in the actor state store, so if the pod
 * restarts the workflow is replayed from that history and carries on where it
 * stopped. Because of the replays this code must be deterministic: no I/O, no
 * clock, no random values here. All of that belongs in activities.
 */
public class EmployeeOnboardingWorkflow implements Workflow {

    public static final String APPROVAL_EVENT = "approval";

    // Workflow-level retries on top of the sidecar's resiliency policy. These
    // are durable: a retry scheduled before a restart still happens after it.
    static final WorkflowTaskOptions RETRY = new WorkflowTaskOptions(
            WorkflowTaskRetryPolicy.newBuilder()
                    .setMaxNumberOfAttempts(3)
                    .setFirstRetryInterval(Duration.ofSeconds(2))
                    .setBackoffCoefficient(2.0)
                    .setMaxRetryInterval(Duration.ofSeconds(10))
                    .build());

    @Override
    public WorkflowStub create() {
        return ctx -> ctx.complete(run(ctx, ctx.getInput(OnboardingInput.class)));
    }

    static OnboardingResult run(WorkflowContext ctx, OnboardingInput input) {
        var employee = input.employee();
        // Replay-safe logger: does not repeat lines when history is replayed
        var log = ctx.getLogger();

        ctx.setCustomStatus("VALIDATING_DEPARTMENT");
        // If department-service is still down after all retries this throws and
        // the workflow ends as FAILED, with the error in its failure details
        Boolean exists = ctx.callActivity(ValidateDepartmentActivity.NAME,
                employee.departmentId(), RETRY, Boolean.class).await();
        if (!Boolean.TRUE.equals(exists)) {
            log.info("Onboarding {} rejected: department {} does not exist",
                    employee.id(), employee.departmentId());
            return OnboardingResult.rejected(
                    "Department " + employee.departmentId() + " does not exist");
        }

        ctx.setCustomStatus("WAITING_FOR_APPROVAL");
        ApprovalDecision decision;
        try {
            // A durable timer: the workflow is unloaded while it waits, and
            // nothing is lost if the pod restarts in the meantime
            decision = ctx.waitForExternalEvent(APPROVAL_EVENT,
                    Duration.ofSeconds(input.approvalTimeoutSeconds()),
                    ApprovalDecision.class).await();
        } catch (TaskCanceledException e) {
            log.info("Onboarding {} rejected: no approval in time", employee.id());
            return OnboardingResult.rejected(
                    "No approval within " + input.approvalTimeoutSeconds() + "s");
        }
        if (decision == null || !decision.approved()) {
            String by = decision == null ? null : decision.approver();
            log.info("Onboarding {} rejected by {}", employee.id(), by);
            return OnboardingResult.rejected("Rejected by " + by);
        }

        ctx.setCustomStatus("PUBLISHING");
        ctx.callActivity(PublishEmployeeCreatedActivity.NAME, employee, RETRY).await();

        ctx.setCustomStatus("DONE");
        log.info("Employee {} onboarded, approved by {}", employee.id(), decision.approver());
        return OnboardingResult.onboarded();
    }
}
