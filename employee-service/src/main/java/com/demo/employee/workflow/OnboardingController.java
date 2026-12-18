package com.demo.employee.workflow;

import com.demo.employee.EmployeeCreatedEvent;
import io.dapr.workflows.client.DaprWorkflowClient;
import io.dapr.workflows.client.WorkflowState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Starts onboarding workflows, shows their state and takes the approval.
 *
 *   POST /employees/onboarding                    start, returns the instance ID
 *   GET  /employees/onboarding/{id}               runtime status and result
 *   POST /employees/onboarding/{id}/approval      raise the approval event
 */
@RestController
@RequestMapping("/employees/onboarding")
public class OnboardingController {

    private static final Logger log = LoggerFactory.getLogger(OnboardingController.class);

    private final DaprWorkflowClient workflows;
    private final Duration approvalTimeout;

    public OnboardingController(
            DaprWorkflowClient workflows,
            @Value("${onboarding.approval.timeout:10m}") Duration approvalTimeout) {
        this.workflows = workflows;
        this.approvalTimeout = approvalTimeout;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> start(@RequestBody EmployeeCreatedEvent employee) {
        String instanceId = workflows.scheduleNewWorkflow(EmployeeOnboardingWorkflow.class,
                new OnboardingInput(employee, approvalTimeout.toSeconds()));
        log.info("Onboarding workflow {} started for employee {}", instanceId, employee.id());

        return ResponseEntity.accepted()
                .location(URI.create("/employees/onboarding/" + instanceId))
                .body(Map.of(
                        "instanceId", instanceId,
                        "message", "Onboarding started, waiting for approval"));
    }

    @GetMapping("/{instanceId}")
    public ResponseEntity<Map<String, Object>> status(@PathVariable String instanceId) {
        WorkflowState state = workflows.getWorkflowState(instanceId, true);
        if (state == null) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("instanceId", instanceId);
        body.put("runtimeStatus", state.getRuntimeStatus());
        body.put("createdAt", state.getCreatedAt());
        body.put("lastUpdatedAt", state.getLastUpdatedAt());
        body.put("input", state.readInputAs(OnboardingInput.class));
        if (state.isCompleted()) {
            body.put("result", state.readOutputAs(OnboardingResult.class));
        }
        // The SDK returns empty failure details for workflows that did not fail
        var failure = state.getFailureDetails();
        if (failure != null && failure.getErrorMessage() != null
                && !failure.getErrorMessage().isBlank()) {
            body.put("failure", failure.getErrorMessage());
        }
        return ResponseEntity.ok(body);
    }

    @PostMapping("/{instanceId}/approval")
    public ResponseEntity<Map<String, Object>> approve(
            @PathVariable String instanceId,
            @RequestBody ApprovalDecision decision) {

        WorkflowState state = workflows.getWorkflowState(instanceId, false);
        if (state == null) {
            return ResponseEntity.notFound().build();
        }
        if (!state.isRunning()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "message", "Workflow is " + state.getRuntimeStatus() + ", not waiting for approval"));
        }

        workflows.raiseEvent(instanceId, EmployeeOnboardingWorkflow.APPROVAL_EVENT, decision);
        log.info("Approval {} sent to onboarding workflow {}", decision.approved(), instanceId);

        return ResponseEntity.accepted().body(Map.of(
                "instanceId", instanceId,
                "approved", decision.approved()));
    }
}
