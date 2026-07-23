#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — Split-Brain Guard for Keepalived VIP
# File: /etc/keepalived/split-brain-guard.sh
# Called every 3s by keepalived vrrp_script chk_split_brain (weight -50).
#
# Purpose: detect both nodes claiming MASTER due to network partition, then
#   - lower local priority (via non-zero exit -> weight -50)
#   - release VIP + stop nginx to avoid dual-write (run via notify or here)
# Idempotent: safe to run repeatedly; logs every state transition.
#
# Quorum strategy: a shared witness (3rd node / Consul / etcd) acts as tie-breaker.
#   - We ping the witness; if UNREACHABLE for N consecutive checks AND we are
#     MASTER, we suspect split-brain (peer partitioned from us) and step down.
#   - We also check: if local MASTER + cannot reach peer's real IP AND cannot
#     reach witness => likely isolated, release VIP.
#
# Loop Engineering: split-brain handling + 网关双活故障转移 (avoid dual VIP ownership).
# =============================================================================

set -euo pipefail

# ---- Config (env-overridable) ----
SELF_ROLE="${VRRP_ROLE:-MASTER}"                       # MASTER or BACKUP
PEER_IP="${PEER_IP:-10.0.1.12}"                        # other keepalived node
WITNESS_HOST="${WITNESS_HOST:-10.0.10.250}"            # 3rd-node witness / consul VIP
WITNESS_PORT="${WITNESS_PORT:-8500}"                   # consul http port
WITNESS_KIND="${WITNESS_KIND:-ping}"                   # ping | consul
STATE_DIR="${STATE_DIR:-/run/keepalived}"
FLAG="${STATE_DIR}/split_brain.flag"
LOG="${LOG:-/var/log/keepalived/split-brain-guard.log}"
UNHEALTHY_THRESHOLD="${UNHEALTHY_THRESHOLD:-2}"        # consecutive failures
PING_TIMEOUT="${PING_TIMEOUT:-2}"

mkdir -p "${STATE_DIR}"

log() {
    echo "$(date -Is) [split-brain-guard] $*" >> "${LOG}"
}

witness_reachable() {
    case "${WITNESS_KIND}" in
        ping)
            ping -c1 -W "${PING_TIMEOUT}" "${WITNESS_HOST}" >/dev/null 2>&1
            ;;
        consul)
            curl -s --max-time "${PING_TIMEOUT}" \
                 "http://${WITNESS_HOST}:${WITNESS_PORT}/v1/status/leader" \
                 >/dev/null 2>&1
            ;;
        *)
            ping -c1 -W "${PING_TIMEOUT}" "${WITNESS_HOST}" >/dev/null 2>&1
            ;;
    esac
}

peer_reachable() {
    ping -c1 -W "${PING_TIMEOUT}" "${PEER_IP}" >/dev/null 2>&1
}

release_vip_and_stop_nginx() {
    # Idempotent: only act if not already released
    if [[ -f "${STATE_DIR}/vip_released" ]]; then
        return 0
    fi
    log "ALERT: split-brain suspected — releasing VIP and stopping nginx to avoid dual-write"
    # remove VIP from interface if present (best-effort)
    ip addr del 10.0.1.100/24 dev eth0 2>/dev/null || true
    # stop nginx so no traffic is served from this isolated master
    systemctl stop nginx 2>/dev/null || nginx -s stop 2>/dev/null || true
    touch "${STATE_DIR}/vip_released"
}

recover() {
    if [[ -f "${STATE_DIR}/vip_released" ]]; then
        log "RECOVER: witness/peer reachable again — starting nginx (keepalived will re-acquire VIP per priority)"
        systemctl start nginx 2>/dev/null || nginx 2>/dev/null || true
        rm -f "${STATE_DIR}/vip_released"
    fi
    rm -f "${FLAG}"
    exit 0
}

# ---- Main ----
FAIL_FILE="${STATE_DIR}/witness_fail_count"
fail_count=0
[[ -f "${FAIL_FILE}" ]] && fail_count=$(cat "${FAIL_FILE}" 2>/dev/null || echo 0)

if witness_reachable; then
    echo 0 > "${FAIL_FILE}"
    recover
    exit 0
fi

# witness unreachable
fail_count=$((fail_count + 1))
echo "${fail_count}" > "${FAIL_FILE}"
log "witness ${WITNESS_HOST} unreachable (count=${fail_count})"

if [[ "${fail_count}" -lt "${UNHEALTHY_THRESHOLD}" ]]; then
    exit 0
fi

# witness down >= threshold. Now decide split-brain.
# Split-brain suspected when: witness unreachable AND peer unreachable (we are isolated).
if ! peer_reachable; then
    log "SPLIT-BRAIN suspected: witness unreachable AND peer ${PEER_IP} unreachable while role=${SELF_ROLE}"
    touch "${FLAG}"
    if [[ "${SELF_ROLE}" == "MASTER" ]]; then
        release_vip_and_stop_nginx
    fi
    # non-zero exit -> keepalived applies weight -50 (priority drops, BACKUP wins if healthy)
    exit 1
fi

# witness down but peer reachable -> not split-brain yet; just flag degraded quorum
log "witness down but peer reachable — degraded quorum, no VIP release"
touch "${FLAG}"
exit 0
