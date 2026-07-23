{{/*
Expand the chart name.
*/}}
{{- define "wordbuddy.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{/*
Fully qualified app name (chart-release). Truncated to 63 chars.
*/}}
{{- define "wordbuddy.fullname" -}}
{{- if .Values.fullnameOverride -}}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- $name := default .Chart.Name .Values.nameOverride -}}
{{- if contains $name .Release.Name -}}
{{- .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name $name | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}
{{- end -}}

{{/*
Common labels applied to every resource.
*/}}
{{- define "wordbuddy.labels" -}}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version }}
{{ include "wordbuddy.selectorLabels" . }}
{{- if .Chart.AppVersion }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
app.kubernetes.io/part-of: wordbuddy
wordbuddy.cn/env: {{ .Values.global.env | default "prod" | quote }}
{{- end -}}

{{/*
Selector labels — scoped to a single service by passing a dict
with .root and .svc.
*/}}
{{- define "wordbuddy.selectorLabels" -}}
app.kubernetes.io/name: wordbuddy
{{- end -}}

{{/*
Per-service selector labels. Usage: include "wordbuddy.serviceSelectorLabels" (dict "root" $ "svc" $svc)
*/}}
{{- define "wordbuddy.serviceSelectorLabels" -}}
app.kubernetes.io/name: wordbuddy
app.kubernetes.io/instance: {{ .root.Release.Name }}
app.kubernetes.io/component: {{ .svc.name | quote }}
{{- end -}}

{{/*
Resolve the container image for a service: prefer service.image, fall back to global.
*/}}
{{- define "wordbuddy.image" -}}
{{- $repo := .svc.image.repository | default (printf "%s/%s" .root.Values.global.imageRepo .svc.name) -}}
{{- $tag := .svc.image.tag | default .root.Values.global.imageTag -}}
{{- printf "%s:%s" $repo $tag -}}
{{- end -}}

{{/*
ServiceAccount name for a service.
*/}}
{{- define "wordbuddy.serviceAccountName" -}}
{{- if .svc.serviceAccount.create -}}
{{- printf "%s-%s" .root.Release.Name .svc.name -}}
{{- else -}}
{{- .svc.serviceAccount.name | default (printf "%s-%s" .root.Release.Name .svc.name) -}}
{{- end -}}
{{- end -}}

{{/*
Per-service fullname (release-svc).
*/}}
{{- define "wordbuddy.serviceFullname" -}}
{{- printf "%s-%s" .root.Release.Name .svc.name | trunc 63 | trimSuffix "-" -}}
{{- end -}}
