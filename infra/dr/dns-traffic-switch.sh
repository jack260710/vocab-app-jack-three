#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — DNS / Nginx traffic switch for DR failover
# File: /workspace/infra/dr/dns-traffic-switch.sh
# Purpose: gradual weighted traffic switch primary->DR (10/30/50/100) with sleeps
#          + health checks between each step. Supports DNS weighted records OR
#          nginx dr_upstream weight rewrite + reload. Idempotent per step.
# BC-5: RTO<=5min (full switch bounded by ramp + health gates).
# Loop Engineering: 灾备切换请求路由 (gradual DR request routing).
# =============================================================================
set -euo pipefail

# ---- Config ----
METHOD="${METHOD:-nginx}"            # nginx | dns
RAMP_STEPS="${RAMP_STEPS:-10 30 50 100}"
STEP_SLEEP="${STEP_SLEEP:-30}"        # seconds between steps
HEALTH_URL="${HEALTH_URL:-https://api.wordbuddy.com/healthz}"
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-5}"
# nginx method
NGINX_CONF="${NGINX_CONF:-/etc/nginx/conf.d/dr-failover.conf}"
NGINX_RELOAD="${NGINX_RELOAD:-nginx -s reload}"
PRIMARY_HOSTS="${PRIMARY_HOSTS:-gw1:8000 gw2:8000}"
DR_HOST="${DR_HOST:-dr-gw:8000}"
# dns method (weighted DNS provider, e.g. AWS Route53 / Aliyun DNS)
DNS_PROVIDER="${DNS_PROVIDER:-route53}"   # route53 | aliyun
DNS_ZONE_ID="${DNS_ZONE_ID:-Z_WORDBUDDY_API}"
DNS_RECORD="${DNS_RECORD:-api.wordbuddy.com.}"
DNS_PRIMARY_VALUE="${DNS_PRIMARY_VALUE:-10.0.1.100}"
DNS_DR_VALUE="${DNS_DR_VALUE:-10.9.1.100}"
DRY_RUN="${DRY_RUN:-0}"
[[ "${1:-}" == "-n" ]] && DRY_RUN=1
# allow explicit target step: ./dns-traffic-switch.sh 50
[[ "${1:-}" =~ ^[0-9]+$ ]] && RAMP_STEPS="$1"

LOG="${LOG:-/var/log/wordbuddy-dr/dns-traffic-switch.log}"
mkdir -p "$(dirname "${LOG}")"
log() { echo "$(date -Is) [traffic-switch] $*" | tee -a "${LOG}"; }
die() { log "ERROR: $*"; exit 1; }

health_check() {
    local i
    for i in 1 2 3; do
        if curl -sk --max-time "${HEALTH_TIMEOUT}" "${HEALTH_URL}" >/dev/null 2>&1; then
            log "health OK (${HEALTH_URL})"
            return 0
        fi
        sleep 5
    done
    return 1
}

# Rewrite nginx dr-failover.conf weights: primary weight = (100-dr_pct), dr weight = dr_pct
set_nginx_weights() {
    local dr_pct="$1"
    local pri_pct=$((100 - dr_pct))
    log "Setting nginx weights: primary=${pri_pct} dr=${dr_pct}"
    if [[ "${DRY_RUN}" == "1" ]]; then
        log "[dry-run] rewrite ${NGINX_CONF} -> primary weight ${pri_pct}, dr weight ${dr_pct}"
        return 0
    fi
    # idempotent rewrite of the upstream gateway_dr_split server weights
    tmp=$(mktemp)
    awk -v pri="${pri_pct}" -v dr="${dr_pct}" '
        /^    server gw1:8000 weight=/ { print "    server gw1:8000 weight=" pri " max_fails=3 fail_timeout=10s;"; next }
        /^    server gw2:8000 weight=/ { print "    server gw2:8000 weight=" pri " max_fails=3 fail_timeout=10s;"; next }
        /^    server dr-gw:8000 weight=/ { print "    server dr-gw:8000 weight=" dr " max_fails=3 fail_timeout=10s;"; next }
        { print }
    ' "${NGINX_CONF}" > "${tmp}"
    # enable dr routing map flag
    touch /run/nginx/dr_routing 2>/dev/null || true
    mv "${tmp}" "${NGINX_CONF}"
    nginx -t >/dev/null 2>&1 || die "nginx -t failed after weight rewrite"
    eval "${NGINX_RELOAD}"
    log "nginx reloaded with primary=${pri_pct} dr=${dr_pct}"
}

# DNS weighted record update (Route53 weighted routing policy)
set_dns_weights() {
    local dr_pct="$1"
    local pri_pct=$((100 - dr_pct))
    log "Setting DNS weights: primary=${pri_pct} dr=${dr_pct} (${DNS_PROVIDER})"
    if [[ "${DRY_RUN}" == "1" ]]; then
        log "[dry-run] ${DNS_PROVIDER} change-resource-record-sets: primary weight ${pri_pct}, dr weight ${dr_pct}"
        return 0
    fi
    case "${DNS_PROVIDER}" in
        route53)
            aws route53 change-resource-record-sets --hosted-zone-id "${DNS_ZONE_ID}" \
                --change-batch "{
  \"Changes\":[
    {\"Action\":\"UPSERT\",\"ResourceRecordSet\":{\"Name\":\"${DNS_RECORD}\",\"Type\":\"A\",\"SetIdentifier\":\"primary\",\"Weight\":${pri_pct},\"TTL\":30,\"ResourceRecords\":[{\"Value\":\"${DNS_PRIMARY_VALUE}\"}]}},
    {\"Action\":\"UPSERT\",\"ResourceRecordSet\":{\"Name\":\"${DNS_RECORD}\",\"Type\":\"A\",\"SetIdentifier\":\"dr\",\"Weight\":${dr_pct},\"TTL\":30,\"ResourceRecords\":[{\"Value\":\"${DNS_DR_VALUE}\"}]}}
  ]
}" >/dev/null || die "Route53 update failed"
            ;;
        aliyun)
            aliyun alidns UpdateDomainRecord --RecordId "${DNS_RECORD_ID:-x}" \
                --RR api --Type A --Value "${DNS_DR_VALUE}" --TTL 30 >/dev/null 2>&1 \
                || log "WARN: aliyun DNS update needs RecordId; manual switch may be required"
            ;;
        *)
            die "Unknown DNS_PROVIDER: ${DNS_PROVIDER}"
            ;;
    esac
    log "DNS weights applied."
}

apply_step() {
    local dr_pct="$1"
    case "${METHOD}" in
        nginx) set_nginx_weights "${dr_pct}" ;;
        dns)   set_dns_weights "${dr_pct}" ;;
        *)     die "Unknown METHOD: ${METHOD}" ;;
    esac
}

# ---- Main ----
log "METHOD=${METHOD} RAMP_STEPS='${RAMP_STEPS}' STEP_SLEEP=${STEP_SLEEP}s DRY_RUN=${DRY_RUN}"

# initial health gate
health_check || die "Pre-switch health check failed at ${HEALTH_URL}"

for step in ${RAMP_STEPS}; do
    log "=== RAMP step: DR ${step}% ==="
    apply_step "${step}"
    log "Sleeping ${STEP_SLEEP}s to let traffic settle..."
    sleep "${STEP_SLEEP}"
    if ! health_check; then
        log "Health check FAILED at DR=${step}% — ROLLING BACK to primary 100%"
        apply_step 0
        die "Rolled back. Investigate DR before retrying."
    fi
    log "Step DR=${step}% healthy."
done

log "Traffic switch COMPLETE: DR now serving 100%. Monitor error rate + latency for 10 min."
log "Switchback: re-run with RAMP_STEPS='100 50 30 10 0' (reverse) once primary restored."
exit 0
