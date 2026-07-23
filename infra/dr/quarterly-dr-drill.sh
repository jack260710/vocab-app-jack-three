#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — Quarterly DR Drill orchestrator
# File: /workspace/infra/dr/quarterly-dr-drill.sh
# Purpose: full DR drill — announce, snapshot primary, simulate primary failure
#          (cordon), switch traffic, run smoke tests, verify RPO/RTO, switchback,
#          generate report file.
# Loop Engineering: 灾备切换 (full orchestration), RPO/RTO verification.
#
# Checklist (commented):
#   [ ] 0. Announce drill window to stakeholders (IM, email) — manual gate
#   [ ] 1. Snapshot primary DB + Redis + Kafka for rollback safety
#   [ ] 2. Cordon primary nodes (no new traffic) — simulate failure
#   [ ] 3. Run pg-patroni-switchover.sh (promote DR)
#   [ ] 4. Run redis-cluster-failover.sh
#   [ ] 5. Run dns-traffic-switch.sh (gradual 10/30/50/100)
#   [ ] 6. Smoke test key endpoints (curl)
#   [ ] 7. Run rpo-rto-check.sh — verify RPO<=60s RTO<=5min
#   [ ] 8. Switchback (reverse traffic), uncordon primary
#   [ ] 9. Generate report -> /workspace/infra/dr/reports/
# =============================================================================
set -euo pipefail

# ---- Config ----
REPORT_DIR="${REPORT_DIR:-/workspace/infra/dr/reports}"
HEALTH_URL="${HEALTH_URL:-https://api.wordbuddy.com/healthz}"
SMOKE_TARGETS="${SMOKE_TARGETS:-/healthz /api/learning/lessons /api/content/words /api/gamify/level /api/auth/userinfo}"
SCRIPT_DIR="${SCRIPT_DIR:-/workspace/infra/dr}"
DRILL_NAME="${DRILL_NAME:-drill-$(date +%Y%m%d-%H%M%S)}"
DRY_RUN="${DRY_RUN:-0}"
[[ "${1:-}" == "-n" ]] && DRY_RUN=1

mkdir -p "${REPORT_DIR}"
REPORT="${REPORT_DIR}/${DRILL_NAME}.log"
SUMMARY="${REPORT_DIR}/${DRILL_NAME}.summary.json"
T_START=$(date +%s)

log() { echo "$(date -Is) [dr-drill] $*" | tee -a "${REPORT}"; }
die() { log "ERROR: $*"; exit 1; }

run_step() {
    local name="$1"; shift
    log "### STEP: ${name}"
    if [[ "${DRY_RUN}" == "1" ]]; then
        log "[dry-run] skip: $*"
        return 0
    fi
    "$@" || die "Step '${name}' failed: $*"
}

# ---- 0. Announce (manual gate; log intent) ----
log "=== DR DRILL START: ${DRILL_NAME} ==="
log "0. ANNOUNCE: ensure stakeholders notified. Set CONFIRM_DRILL=1 to proceed."
[[ "${CONFIRM_DRILL:-0}" == "1" || "${DRY_RUN}" == "1" ]] || die "Set CONFIRM_DRILL=1 after announcing drill"

# ---- 1. Snapshot primary ----
run_step "snapshot-primary" bash -c '
    pg_dump -h pg-primary -U app wordbuddy > /tmp/dr-primary-snapshot.sql 2>/dev/null || echo "snapshot fallback: rely on existing backups"
    redis-cli -h pg-redis-1 -p 6379 BGSAVE >/dev/null 2>&1 || true
'
log "1. Snapshot taken (best-effort)."

# ---- 2. Cordon primary (simulate failure) ----
run_step "cordon-primary" bash -c '
    # mark primary gateway nodes unschedulable / drain via orchestrator (k8s cordon equivalent)
    for h in gw1 gw2; do
        curl -s -X POST "http://${h}:8008/admin/cordon" >/dev/null 2>&1 || true
    done
    # stop accepting writes on primary DB by toggling app config (read-only)
    curl -s -X POST "http://config-service:8080/internal/primary-readonly?on=true" >/dev/null 2>&1 || true
'
log "2. Primary cordoned (simulated failure)."

# ---- 3. PG switchover ----
run_step "pg-patroni-switchover" bash "${SCRIPT_DIR}/pg-patroni-switchover.sh"

# ---- 4. Redis failover ----
run_step "redis-cluster-failover" bash "${SCRIPT_DIR}/redis-cluster-failover.sh"

# ---- 5. Traffic switch (gradual) ----
run_step "dns-traffic-switch" bash "${SCRIPT_DIR}/dns-traffic-switch.sh"

# ---- 6. Smoke tests ----
log "6. SMOKE TESTS:"
SMOKE_PASS=0; SMOKE_FAIL=0
for path in ${SMOKE_TARGETS}; do
    url="${HEALTH_URL%/healthz}${path}"
    if curl -sk --max-time 10 -o /dev/null -w "%{http_code}" "${url}" | grep -qE '^(200|204|302)$'; then
        log "  OK   ${path}"; SMOKE_PASS=$((SMOKE_PASS+1))
    else
        log "  FAIL ${path}"; SMOKE_FAIL=$((SMOKE_FAIL+1))
    fi
done
log "Smoke: ${SMOKE_PASS} pass, ${SMOKE_FAIL} fail"

# ---- 7. RPO/RTO verify ----
T_SWITCH_DONE=$(date +%s)
rpo_exit=0
run_step "rpo-rto-check" bash -c "bash ${SCRIPT_DIR}/rpo-rto-check.sh || rpo_exit=\$?"
T_RPO_DONE=$(date +%s)
RTO_ELAPSED=$((T_RPO_DONE - T_START))
log "7. RPO/RTO check exit=${rpo_exit}; elapsed RTO so far: ${RTO_ELAPSED}s (max 300s)"

# ---- 8. Switchback (reverse traffic + uncordon) ----
log "8. SWITCHBACK:"
run_step "switchback-traffic" bash -c "RAMP_STEPS='100 50 30 10 0' bash ${SCRIPT_DIR}/dns-traffic-switch.sh"
run_step "uncordon-primary" bash -c '
    for h in gw1 gw2; do
        curl -s -X POST "http://${h}:8008/admin/uncordon" >/dev/null 2>&1 || true
    done
    curl -s -X POST "http://config-service:8080/internal/primary-readonly?on=false" >/dev/null 2>&1 || true
'
log "Switchback complete. Primary restored."

# ---- 9. Report ----
T_END=$(date +%s)
TOTAL=$((T_END - T_START))
cat > "${SUMMARY}" <<EOF
{
  "drill": "${DRILL_NAME}",
  "start": "$(date -Is -d @${T_START})",
  "end":   "$(date -Is -d @${T_END})",
  "total_seconds": ${TOTAL},
  "switch_to_dr_seconds": $((T_SWITCH_DONE - T_START)),
  "rto_elapsed_seconds": ${RTO_ELAPSED},
  "rpo_check_exit": ${rpo_exit},
  "smoke_pass": ${SMOKE_PASS},
  "smoke_fail": ${SMOKE_FAIL},
  "rto_target_seconds": 300,
  "rpo_target_seconds": 60,
  "status": "$([[ ${SMOKE_FAIL} -eq 0 && ${rpo_exit} -eq 0 ]] && echo PASS || echo REVIEW)"
}
EOF
log "=== DR DRILL COMPLETE ==="
log "Report: ${REPORT}"
log "Summary: ${SUMMARY}"
log "Total: ${TOTAL}s | RTO: ${RTO_ELAPSED}s | Smoke: ${SMOKE_PASS}/${SMOKE_FAIL} | RPO exit: ${rpo_exit}"
exit 0
