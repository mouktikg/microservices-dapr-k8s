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
Replicas: 2 to 10, set by KEDA from the Kafka consumer lag (see below)
Dapr app ID: `department-service`

## Kafka consumers

Each topic has its own Dapr pub/sub component and Kafka consumer group, both
made from the `department.kafkaPubsub` template in `templates/_helpers.tpl`:

| Topic | Component | Consumer group | Endpoint |
|---|---|---|---|
| `employee-events` | `employee-events-pubsub` | `department-employee-events` | `POST /events/employees` |
| `employee-transfers` | `employee-transfers-pubsub` | `department-employee-transfers` | `POST /events/employee-transfers` |

To add a topic: add it under `kafka.topics` in `values.yaml`, add an `include`
line to `templates/dapr-pubsub.yml`, and add a controller for its route.

### Ordering and acknowledgements

- employee-service publishes with the employee ID as the Kafka key, so all
  events for one employee are in the same partition.
- Dapr hands over one partition's events one at a time, and commits an offset
  only after the app answers `SUCCESS`, or after the event is in the `dlq` topic.
- A failing event is retried (`resiliency.yml`) before the next event of its
  partition, so the order for each employee is kept.
- Delivery is at least once: after a pod restart or a rebalance an event can
  arrive twice, so handlers must be safe to repeat.

### Concurrency

Different partitions are processed in parallel. `dapr.appMaxConcurrency`
(default 4) limits how many events one pod handles at the same time.

## KEDA scaling

KEDA scales the pods on consumer lag: one pod for every `keda.lagThreshold`
(20) unprocessed events, from 2 up to 10 pods. With 10 partitions per topic,
more pods would get no partitions. Install KEDA once per cluster:

```powershell
helm repo add kedacore https://kedacore.github.io/charts
helm install keda kedacore/keda --namespace keda --create-namespace
```

The topics need 10 partitions. Partitions can be added but never removed:

```powershell
docker exec kafka-1 /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --alter --topic employee-events --partitions 10
docker exec kafka-1 /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --alter --topic employee-transfers --partitions 10
```

Watch the scaling:

```powershell
kubectl get scaledobject,hpa,pods -n microservices
docker exec kafka-1 /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group department-employee-transfers
```

To build up lag in a test, slow down the handlers with
`--set config.processingDelay=200ms`.
