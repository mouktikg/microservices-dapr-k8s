{{- define "microservice.name" -}}
{{- .Chart.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{/*
A Dapr Kafka pub/sub component for one topic.
Call with (dict "root" $ "topic" .Values.kafka.topics.<name>).
*/}}
{{- define "department.kafkaPubsub" -}}
apiVersion: dapr.io/v1alpha1
kind: Component
metadata:
  name: {{ .topic.pubsub }}
  namespace: {{ .root.Release.Namespace }}
spec:
  type: pubsub.kafka
  version: v1
  metadata:
    - name: brokers
      value: {{ .root.Values.kafka.brokers | quote }}

    - name: authType
      value: "none"

    - name: disableTls
      value: "true"

    # Its own group, so this topic's offsets and lag are tracked separately
    - name: consumerGroup
      value: {{ .topic.consumerGroup | quote }}

    # With no committed offset, start from the oldest event so none are skipped
    - name: initialOffset
      value: "oldest"

    # If an event can't be handled or sent to the dead-letter topic, keep
    # retrying it instead of moving on, so its offset is never committed early
    - name: consumeRetryEnabled
      value: "true"

scopes:
  - department-service
{{- end -}}

{{- define "microservice.fullname" -}}
{{- printf "%s-%s" .Release.Name .Chart.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}
