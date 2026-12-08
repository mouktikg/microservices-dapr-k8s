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
docker build -t employee-service:0.0.1 .
```

The Dockerfile uses a Java 26 build stage and Java 26 runtime stage.
Confirm the `gradle:9.9.3-jdk26` image is available in your Docker environment
before building. If Docker cannot pull that tag, we can adjust the build image
to an available Java 26 Gradle image.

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