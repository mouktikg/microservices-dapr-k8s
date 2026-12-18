# employee-service - Docker and Helm deployment

This project uses Java 26, Gradle 9.9.3, and Spring Boot 3.5.9.

## Build locally

From this project directory:

```powershell
gradle clean build
```

## Run locally

```powershell
gradle bootRun
```

## Build the container image

```powershell
./gradlew build
docker build -t employee-service:0.0.1 .
```

The image only copies in `build/libs/app.jar`, so build the jar with Gradle first.
In CI the image job reuses the jar from the build job, so dependencies are
downloaded once and use the Gradle cache.

## Deploy with Helm

The Dapr control plane must already be installed in the Kubernetes cluster,
and the image must be available to the cluster nodes.

```powershell
helm upgrade --install employee-service ./helm/employee-service --namespace microservices --create-namespace
```

Application port: 8081
Replicas: 2 (configured in `helm/employee-service/values.yaml`)
Dapr app ID: `employee-service`
\n\n## Dapr service invocation\n\nEmployee Service exposes `GET /employees/department`. It invokes the Dapr sidecar at port 3500, targeting the Dapr app ID `department-service` and method `/departments`. Deploy Department Service first. See `README-DAPR-INVOCATION.md` for the request flow and test commands.\n
## Dapr workflow

`POST /employees/onboarding` starts a durable onboarding workflow (check the department, wait for approval, publish the event). It needs the Redis actor state store in `templates/dapr-statestore.yml`. See `README-DAPR-WORKFLOW.md`.
