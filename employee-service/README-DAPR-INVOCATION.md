# Employee -> Department invocation through Dapr

The Employee Service now contains an actual Dapr service-invocation client.

## Request flow

1. Call `GET /employees/department` on Employee Service.
2. Employee Service calls its local Dapr sidecar at `http://localhost:3500`.
3. The sidecar invokes the Dapr app ID `department-service`.
4. Dapr routes the request to `GET /departments` on Department Service.
5. Department Service's response is returned through Dapr to Employee Service.

## Dapr invocation URL used by the code

The code uses the Dapr Java SDK (`DaprClient.invokeHttpClient("department-service")`),
which builds this URL itself:

```text
http://localhost:3500/v1.0/invoke/department-service/method/departments
```

The port is not in the code. The SDK reads `DAPR_HTTP_PORT` and `DAPR_GRPC_PORT`,
which Dapr sets in every pod with a sidecar, and falls back to 3500 and 50001.
Event publishing (`DaprClient.publishEvent`) goes to the sidecar over gRPC.

## Kubernetes deployment

The Employee Deployment Helm template already enables Dapr sidecar injection
with app ID `employee-service` and app port `8081`. The Department Deployment
enables Dapr with app ID `department-service` and app port `8082`.

Deploy Department Service before Employee Service so the target app ID is available.

## Test after both services are deployed

Port-forward Employee Service in one terminal:

```powershell
kubectl port-forward svc/employee-service-employee-service 8081:8081 -n microservices
```

In another terminal:

```powershell
curl http://localhost:8081/employees/department
```

The response should include employee records and the Department Service response.

## Important

A Dapr-enabled Kubernetes deployment injects a sidecar into each application pod.
If running Employee Service directly from IntelliJ outside Kubernetes, its local
Dapr sidecar must also be started and configured to discover/invoke Department
Service. The Kubernetes deployment is the intended path for this lab.
