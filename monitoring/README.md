# Monitoring with Prometheus and Grafana

Prometheus scrapes two endpoints on every pod:

| Source | Port | Path | Shows |
|---|---|---|---|
| Spring Boot | 8081 / 8082 | `/actuator/prometheus` | HTTP requests, JVM, business counters |
| Dapr sidecar | 9090 | `/metrics` | Retries, circuit breakers, pub/sub |

## Install

```powershell
helm upgrade --install monitoring kube-prometheus-stack --repo https://prometheus-community.github.io/helm-charts --version 96.2.1 --namespace monitoring --create-namespace -f monitoring/values.yaml --wait --timeout 10m
kubectl create configmap microservices-dashboard -n monitoring --from-file=monitoring/dashboard.json
kubectl label configmap microservices-dashboard -n monitoring grafana_dashboard=1
```

## Open Grafana

```powershell
kubectl port-forward svc/monitoring-grafana 3000:80 -n monitoring
```

Open http://localhost:3000 and log in as `admin`. Get the password with:

```powershell
$p = kubectl get secret monitoring-grafana -n monitoring -o jsonpath="{.data.admin-password}"
[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($p))
```

The dashboard is called **Microservices**.

## Open Prometheus

```powershell
kubectl port-forward svc/monitoring-kube-prometheus-prometheus 9090:9090 -n monitoring
```

Check http://localhost:9090/targets: the `microservices` targets should be UP.

## Business counters

| Metric | `result` label |
|---|---|
| `employee_events_published_total` | `success`, `failure` |
| `employee_department_lookups_total` | `success`, `fallback` |
| `employee_events_consumed_total` | `accepted`, `rejected` |

The two `employee_events_*` counters also have a `topic` label: `employee-events` or `employee-transfers`.

`employee_events_in_flight` is a gauge: the events each department-service pod is processing right now.
