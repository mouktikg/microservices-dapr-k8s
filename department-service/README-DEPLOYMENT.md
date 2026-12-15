# department-service - Docker and Helm deployment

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
docker build -t department-service:0.0.1 .
```

The image only copies in `build/libs/app.jar`, so build the jar with Gradle first.
In CI the image job reuses the jar from the build job, so dependencies are
downloaded once and use the Gradle cache.

## Deploy with Helm

The Dapr control plane must already be installed in the Kubernetes cluster,
and the image must be available to the cluster nodes.

```powershell
helm upgrade --install department-service ./helm/department-service --namespace microservices --create-namespace
```

Application port: 8082
Replicas: 2 (configured in `helm/department-service/values.yaml`)
Dapr app ID: `department-service`
