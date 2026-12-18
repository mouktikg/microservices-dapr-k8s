package com.demo.employee.workflow;

import com.demo.employee.EmployeeCreatedEvent;
import io.dapr.durabletask.Task;
import io.dapr.durabletask.TaskCanceledException;
import io.dapr.workflows.WorkflowContext;
import io.dapr.workflows.WorkflowTaskOptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Runs the workflow logic against a mocked context: no sidecar needed. */
class EmployeeOnboardingWorkflowTests {

    private static final EmployeeCreatedEvent RAVI = new EmployeeCreatedEvent(3, "Ravi", 101);
    private static final OnboardingInput INPUT = new OnboardingInput(RAVI, 60);

    private WorkflowContext ctx;

    @BeforeEach
    void setUp() {
        ctx = mock(WorkflowContext.class);
        when(ctx.getLogger()).thenReturn(LoggerFactory.getLogger("test"));
        Task<Void> published = done(null);
        when(ctx.callActivity(eq(PublishEmployeeCreatedActivity.NAME), any(), any(WorkflowTaskOptions.class)))
                .thenReturn(published);
    }

    @Test
    void approvedEmployeeIsPublished() {
        departmentExists(true);
        Task<ApprovalDecision> approved = done(new ApprovalDecision(true, "manager", "welcome"));
        approval(approved);

        OnboardingResult result = EmployeeOnboardingWorkflow.run(ctx, INPUT);

        assertEquals(OnboardingResult.ONBOARDED, result.outcome());
        verify(ctx).callActivity(PublishEmployeeCreatedActivity.NAME, RAVI,
                EmployeeOnboardingWorkflow.RETRY);
    }

    @Test
    void unknownDepartmentIsRejectedWithoutWaiting() {
        departmentExists(false);

        OnboardingResult result = EmployeeOnboardingWorkflow.run(ctx, INPUT);

        assertEquals(OnboardingResult.REJECTED, result.outcome());
        verify(ctx, never()).waitForExternalEvent(any(), any(Duration.class), any());
        assertNotPublished();
    }

    @Test
    void rejectedApprovalIsNotPublished() {
        departmentExists(true);
        Task<ApprovalDecision> rejected = done(new ApprovalDecision(false, "manager", "no budget"));
        approval(rejected);

        OnboardingResult result = EmployeeOnboardingWorkflow.run(ctx, INPUT);

        assertEquals(OnboardingResult.REJECTED, result.outcome());
        assertEquals("Rejected by manager", result.reason());
        assertNotPublished();
    }

    @Test
    void approvalTimeoutRejects() {
        departmentExists(true);
        Task<ApprovalDecision> timedOut = mock(Task.class);
        TaskCanceledException timeout = mock(TaskCanceledException.class);
        when(timedOut.await()).thenThrow(timeout);
        approval(timedOut);

        OnboardingResult result = EmployeeOnboardingWorkflow.run(ctx, INPUT);

        assertEquals(OnboardingResult.REJECTED, result.outcome());
        assertEquals("No approval within 60s", result.reason());
        assertNotPublished();
    }

    private void departmentExists(boolean exists) {
        Task<Boolean> answer = done(exists);
        when(ctx.callActivity(ValidateDepartmentActivity.NAME, 101,
                EmployeeOnboardingWorkflow.RETRY, Boolean.class)).thenReturn(answer);
    }

    private void approval(Task<ApprovalDecision> task) {
        when(ctx.waitForExternalEvent(EmployeeOnboardingWorkflow.APPROVAL_EVENT,
                Duration.ofSeconds(60), ApprovalDecision.class)).thenReturn(task);
    }

    private void assertNotPublished() {
        verify(ctx, never()).callActivity(eq(PublishEmployeeCreatedActivity.NAME), any(), any(WorkflowTaskOptions.class));
    }

    @SuppressWarnings("unchecked")
    private static <V> Task<V> done(V value) {
        Task<V> task = mock(Task.class);
        when(task.await()).thenReturn(value);
        return task;
    }
}
