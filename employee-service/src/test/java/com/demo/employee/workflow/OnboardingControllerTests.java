package com.demo.employee.workflow;

import io.dapr.workflows.client.DaprWorkflowClient;
import io.dapr.workflows.client.WorkflowFailureDetails;
import io.dapr.workflows.client.WorkflowRuntimeStatus;
import io.dapr.workflows.client.WorkflowState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "dapr.workflow.enabled=false",
        "onboarding.approval.timeout=90s"
})
@AutoConfigureMockMvc
class OnboardingControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DaprWorkflowClient workflows;

    @Test
    void startSchedulesWorkflowWithConfiguredTimeout() throws Exception {
        when(workflows.scheduleNewWorkflow(eq(EmployeeOnboardingWorkflow.class), any(Object.class)))
                .thenReturn("wf-1");

        mockMvc.perform(post("/employees/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":3,"name":"Ravi","departmentId":101}"""))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "/employees/onboarding/wf-1"))
                .andExpect(jsonPath("$.instanceId").value("wf-1"));

        verify(workflows).scheduleNewWorkflow(EmployeeOnboardingWorkflow.class,
                new OnboardingInput(new com.demo.employee.EmployeeCreatedEvent(3, "Ravi", 101), 90));
    }

    @Test
    void approvalIsRaisedOnRunningWorkflow() throws Exception {
        WorkflowState state = state(WorkflowRuntimeStatus.RUNNING);
        when(state.isRunning()).thenReturn(true);
        when(workflows.getWorkflowState("wf-1", false)).thenReturn(state);

        approve("wf-1").andExpect(status().isAccepted());

        verify(workflows).raiseEvent("wf-1", EmployeeOnboardingWorkflow.APPROVAL_EVENT,
                new ApprovalDecision(true, "manager", "ok"));
    }

    @Test
    void approvalOnFinishedWorkflowIsConflict() throws Exception {
        WorkflowState state = state(WorkflowRuntimeStatus.COMPLETED);
        when(workflows.getWorkflowState("wf-1", false)).thenReturn(state);

        approve("wf-1").andExpect(status().isConflict());

        verify(workflows, never()).raiseEvent(any(), any(), any());
    }

    @Test
    void completedWorkflowHasResultAndNoFailure() throws Exception {
        WorkflowState state = state(WorkflowRuntimeStatus.COMPLETED);
        when(state.isCompleted()).thenReturn(true);
        when(state.readOutputAs(OnboardingResult.class))
                .thenReturn(OnboardingResult.rejected("Department 999 does not exist"));
        WorkflowFailureDetails empty = mock(WorkflowFailureDetails.class);
        when(empty.getErrorMessage()).thenReturn("");
        when(state.getFailureDetails()).thenReturn(empty);
        when(workflows.getWorkflowState("wf-1", true)).thenReturn(state);

        mockMvc.perform(get("/employees/onboarding/wf-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.outcome").value("REJECTED"))
                .andExpect(jsonPath("$.failure").doesNotExist());
    }

    @Test
    void failedWorkflowShowsError() throws Exception {
        WorkflowState state = state(WorkflowRuntimeStatus.FAILED);
        WorkflowFailureDetails failure = mock(WorkflowFailureDetails.class);
        when(failure.getErrorMessage()).thenReturn("department-service answered 500");
        when(state.getFailureDetails()).thenReturn(failure);
        when(workflows.getWorkflowState("wf-1", true)).thenReturn(state);

        mockMvc.perform(get("/employees/onboarding/wf-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runtimeStatus").value("FAILED"))
                .andExpect(jsonPath("$.failure").value("department-service answered 500"));
    }

    @Test
    void unknownWorkflowIsNotFound() throws Exception {
        mockMvc.perform(get("/employees/onboarding/nope")).andExpect(status().isNotFound());
        approve("nope").andExpect(status().isNotFound());
    }

    private org.springframework.test.web.servlet.ResultActions approve(String id) throws Exception {
        return mockMvc.perform(post("/employees/onboarding/" + id + "/approval")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"approved":true,"approver":"manager","comment":"ok"}"""));
    }

    private static WorkflowState state(WorkflowRuntimeStatus status) {
        WorkflowState state = mock(WorkflowState.class);
        when(state.getRuntimeStatus()).thenReturn(status);
        return state;
    }
}
