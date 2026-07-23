#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — PostgreSQL Patroni switchover/failover (PRIMARY -> DR)
# File: /workspace/infra/dr/pg-patroni-switchover.sh
# Purpose: promote DR standby to primary, verify RPO (replication lag <=60s),
#          repoint app DSN via Patroni REST + config update. Runs on primary-down.
# BC-5: RPO <= 1 min, RTO <= 5 min.
# Loop Engineering: 灾备切换 (DB), RPO/RTO enforcement.
# =============================================================================
set -euo pipefail

# ---- Config (env-overridable) ----
PRIMARY_PATRONI_API="${PRIMARY_PATRONI_API:-http://pg-primary:8008}"
DR_PATRONI_API="${DR_PATRONI_API:-http://dr-pg:8008}"
PRIMARY_DSN="${PRIMARY_DSN:-postgres://app:***@pg-primary.service:5432/wordbuddy}"
DR_DSN="${DR_DSN:-postgres://app:***@dr-pg.service:5432/wordbuddy}"
APP_DSN_FILE="${APP_DSN_FILE:-/etc/wordbuddy/db-dsn.env}"
RPO_MAX_SECONDS="${RPO_MAX_SECONDS:-60}"
VERIFY_TIMEOUT="${VERIFY_TIMEOUT:-120}"
VERIFY_INTERVAL="${VERIFY_INTERVAL:-5}"
MODE="${MODE:-failover}"   # failover (primary-down) | switchover (planned)
DRY_RUN="${DRY_RUN:-0}"
[[ "${1:-}" == "-n" ]] && DRY_RUN=1

LOG="${LOG:-/var/log/wordbuddy-dr/pg-patroni-switchover.log}"
mkdir -p "$(dirname "${LOG}")"

log() { echo "$(date -Is) [pg-switchover] $*" | tee -a "${LOG}"; }
die() { log "ERROR: $*"; exit 1; }

run() {
    if [[ "${DRY_RUN}" == "1" ]]; then
        log "[dry-run] $*"
    else
        log "[run] $*"
        eval "$@"
    fi
}

patroni_get() { curl -s --max-time 10 "$1" || echo ""; }

current_lag_seconds() {
    # Query DR Patroni for replication lag (last received/replayed LSN delta -> seconds estimate).
    # Falls back to pg_stat_replication on primary when reachable.
    local json lag
    json=$(patroni_get "${DR_PATRONI_API}/cluster" 2>/dev/null || echo "")
    lag=$(echo "${json}" | grep -oE '"lag":[0-9]+' | head -1 | cut -d: -f2 || true)
    if [[ -z "${lag}" ]]; then
        # try pg_wal lsn diff via DR node
        lag=$(curl -s --max-time 10 "${DR_PATRONI_API}/lag" 2>/dev/null | grep -oE '[0-9]+' | head -1 || true)
    fi
    echo "${lag:-999999}"
}

# ---- Pre-checks ----
log "MODE=${MODE} DRY_RUN=${DRY_RUN} RPO_MAX=${RPO_MAX_SECONDS}s"

# 1. Verify DR is healthy & reachable
patroni_get "${DR_PATRONI_API}/health" >/dev/null 2>&1 || die "DR Patroni unreachable: ${DR_PATRONI_API}"

# 2. Check replication lag (RPO) BEFORE promoting
lag=$(current_lag_seconds)
log "Current DR replication lag: ${lag}s (RPO max ${RPO_MAX_SECONDS}s)"
if [[ "${lag}" -gt "${RPO_MAX_SECONDS}" ]]; then
    die "RPO breach imminent: lag ${lag}s > ${RPO_MAX_SECONDS}s. Aborting promote to avoid data loss."
fi

# 3. Confirm primary is actually down (failover mode) — if reachable in failover, abort to avoid split-brain
if [[ "${MODE}" == "failover" ]]; then
    if patroni_get "${PRIMARY_PATRONI_API}/health" >/dev/null 2>&1; then
        die "Primary still reachable in failover mode — aborting to prevent split-brain. Use MODE=switchover for planned."
    fi
    log "Primary unreachable (confirmed down). Proceeding with promote."
fi

# ---- Promote DR standby ----
# Patroni: failover via REST triggers leader election; DR candidate becomes primary.
if [[ "${DRY_RUN}" != "1" ]]; then
    log "Promoting DR standby via Patroni failover API..."
    resp=$(curl -s -X POST -H 'Content-Type: application/json' \
        -d "{\"action\":\"failover\",\"candidate\":\"dr-pg\"}" \
        "${PRIMARY_PATRONI_API}/failover" 2>/dev/null || true)
    log "Patroni failover response: ${resp:-<empty>}"

    # If primary API down (expected in failover), trigger local promote on DR
    if ! patroni_get "${PRIMARY_PATRONI_API}/health" >/dev/null 2>&1; then
        log "Primary API down — triggering promote on DR directly"
        curl -s -X POST "${DR_PATRONI_API}/promote" >/dev/null 2>&1 || die "DR promote failed"
    fi
fi

# ---- Verify DR is now primary ----
log "Waiting for DR to become leader (timeout ${VERIFY_TIMEOUT}s)..."
elapsed=0
while [[ "${elapsed}" -lt "${VERIFY_TIMEOUT}" ]]; do
    role=$(patroni_get "${DR_PATRONI_API}/role" 2>/dev/null || echo "")
    if echo "${role}" | grep -qi "master\|primary\|leader"; then
        log "DR is now PRIMARY (role=${role})"
        break
    fi
    sleep "${VERIFY_INTERVAL}"
    elapsed=$((elapsed + VERIFY_INTERVAL))
done
[[ "${elapsed}" -ge "${VERIFY_TIMEOUT}" ]] && die "DR did not become primary within ${VERIFY_TIMEOUT}s"

# ---- Re-point app DSN ----
log "Re-pointing app DSN to DR via config file: ${APP_DSN_FILE}"
if [[ "${DRY_RUN}" != "1" ]]; then
    tmp=$(mktemp)
    {
        echo "# Updated by pg-patroni-switchover.sh at $(date -Is)"
        echo "export DB_DSN='${DR_DSN}'"
        echo "export DB_ROLE='primary'"
    } > "${tmp}"
    mv "${tmp}" "${APP_DSN_FILE}"
    log "DSN file updated. Services must reload config (signal SIGHUP / restart)."
    # Signal app config refresh (example via config-service webhook)
    curl -s -X POST "http://config-service:8080/internal/refresh?keys=DB_DSN" >/dev/null 2>&1 || \
        log "WARN: config-service refresh webhook failed — manual service reload needed"
fi

log "Switchover COMPLETE. RPO verified <= ${RPO_MAX_SECONDS}s. App DSN -> DR."
log "Post-actions: notify ops, monitor for 15 min, schedule switchback after primary recovery."
exit 0
