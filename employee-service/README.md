# employee-service

Independent Spring Boot microservice.

- Java toolchain: 26
- Gradle: 9.9.3
- Spring Boot: 3.5.9
- Application port: 8081

## Endpoints

- `GET /employees` - returns employee records.
- `GET /employees/department` - calls Department Service through the local Dapr sidecar.
- `GET /employees/health` - health response.

Dapr invocation details: see `README-DAPR-INVOCATION.md`.

Build: `gradle clean build`
Run: `gradle bootRun`

The project includes its own Dockerfile and Helm chart under `helm/employee-service`.
