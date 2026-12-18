# Dapr workflow: employee onboarding

`POST /employees` publishes an employee-created event straight away. The
onboarding workflow does the same publish, but only after two checks, and
Dapr keeps the progress durable in between:

```
POST /employees/onboarding
        |
        v
 ValidateDepartment  --(department missing)-->  REJECTED
   activity: Dapr invoke department-service /departments, 3 attempts with backoff
        |
        v
 wait for "approval" event  --(timeout, default 10m)-->  REJECTED
        |            \--(approved=false)-->  REJECTED
        v
 PublishEmployeeCreated
   activity: publish to employee-events on Kafka (same as POST /employees)
        |
        v
    ONBOARDED
```

Code: `src/main/java/com/demo/employee/workflow/`

| Class | Role |
| --- | --- |
| `EmployeeOnboardingWorkflow` | The orchestration. Deterministic: it is replayed from history after a restart |
| `ValidateDepartmentActivity` | Calls department-service through `DepartmentDaprClient` |
| `PublishEmployeeCreatedActivity` | Publishes through `EmployeeEventPublisher` |
| `WorkflowConfig` | Registers the above and starts the workflow worker; provides `DaprWorkflowClient` |
| `OnboardingController` | REST API to start, query and approve |

## What it needs in the cluster

- The Dapr **placement** and **scheduler** services (installed by `dapr init -k`).
- An **actor state store**. The chart adds `templates/dapr-statestore.yml`,
  a Redis state store with `actorStateStore: "true"`, scoped to
  employee-service. It points at the Redis that `dapr init` runs in Docker
  (`dapr_redis`, reached as `host.docker.internal:6379`, like Kafka). Change
  `workflow.redisHost` in `values.yaml` to use another Redis.

Both replicas run the worker; Dapr places each workflow instance on one of
them, and moves it if that pod goes away.

## Try it

```powershell
# Start: returns the instance ID
curl.exe -s -X POST http://localhost:8081/employees/onboarding `
  -H "Content-Type: application/json" `
  -d '{\"id\":3,\"name\":\"Ravi\",\"departmentId\":101}'

# Status: runtimeStatus is RUNNING while it waits for approval
curl.exe -s http://localhost:8081/employees/onboarding/<instanceId>

# Approve (or send "approved":false to reject)
curl.exe -s -X POST http://localhost:8081/employees/onboarding/<instanceId>/approval `
  -H "Content-Type: application/json" `
  -d '{\"approved\":true,\"approver\":\"manager\",\"comment\":\"welcome\"}'

# Status again: COMPLETED with result.outcome ONBOARDED
curl.exe -s http://localhost:8081/employees/onboarding/<instanceId>
```

Try `"departmentId":999` to see a REJECTED result without waiting for approval.
Delete an employee-service pod while a workflow waits for approval, then
approve it: the workflow resumes on the other pod.

Responses from the approval endpoint: `202` event sent, `404` unknown
instance, `409` the workflow has already finished.

## Settings

| Property | Default | Meaning |
| --- | --- | --- |
| `onboarding.approval.timeout` | `10m` | Time to wait for approval before rejecting |
| `dapr.workflow.enabled` | `true` | Run the workflow worker. Tests set it to `false` (no sidecar) |

## Notes

- If department-service is still failing after all retries, the workflow ends
  as `FAILED`; the status endpoint shows the error under `failure`.
- Activities run at least once. If the pod dies just after publishing, the
  publish activity runs again and department-service can see the event twice.
