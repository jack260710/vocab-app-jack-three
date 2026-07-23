#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — Redis Cluster failover (manual takeover of failing master)
# File: /workspace/infra/dr/redis-cluster-failover.sh
# Purpose: CLUSTER FAILOVER manual for failing master, cluster check, reshard note.
# BC-5: data continuity for hot cache; RPO<=1min via async replication lag check.
# Loop Engineering: 灾备切换 (Redis), RPO enforcement.
# =============================================================================
set -euo pipefail

# ---- Config ----
REDIS_CLI="${REDIS_CLI:-redis-cli}"
PRIMARY_NODE="${PRIMARY_NODE:-pg-redis-1:6379}"      # failing master host:port
DR_REPLICA_NODE="${DR_REPLICA_NODE:-dr-redis-1:6379}" # promoted replica
CLUSTER_NODES_FILE="${CLUSTER_NODES_FILE:-/etc/wordbuddy/redis-cluster.nodes}"
MAX_LAG_SECONDS="${MAX_LAG_SECONDS:-60}"
DRY_RUN="${DRY_RUN:-0}"
[[ "${1:-}" == "-n" ]] && DRY_RUN=1

LOG="${LOG:-/var/log/wordbuddy-dr/redis-cluster-failover.log}"
mkdir -p "$(dirname "${LOG}")"
log() { echo "$(date -Is) [redis-failover] $*" | tee -a "${LOG}"; }
die() { log "ERROR: $*"; exit 1; }
run() { if [[ "${DRY_RUN}" == "1" ]]; then log "[dry-run] $*"; else log "[run] $*"; eval "$@"; fi; }

# ---- Pre-checks ----
log "PRIMARY_NODE=${PRIMARY_NODE} DR_REPLICA=${DR_REPLICA_NODE} DRY_RUN=${DRY_RUN}"

# 1. Confirm the failing master is actually failing / unreachable
host=$(echo "${PRIMARY_NODE}" | cut -d: -f1)
port=$(echo "${PRIMARY_NODE}" | cut -d: -f2)
if ${REDIS_CLI} -h "${host}" -p "${port}" PING >/dev/null 2>&1; then
    log "WARN: primary ${PRIMARY_NODE} still responds to PING — manual failover will be graceful (TAKEOVER not needed)."
    FORCE_FLAG=""
else
    log "Primary ${PRIMARY_NODE} unreachable — will need TAKEOVER (force) on replica."
    FORCE_FLAG="TAKEOVER"
fi

# 2. Check replication lag on DR replica (RPO)
rhost=$(echo "${DR_REPLICA_NODE}" | cut -d: -f1)
rport=$(echo "${DR_REPLICA_NODE}" | cut -d: -f2)
lag=$(${REDIS_CLI} -h "${rhost}" -p "${rport}" INFO replication 2>/dev/null \
        | grep -E '^master_repl_offset|^slave_repl_offset' || echo "")
log "Replication info: ${lag:-<none>}"

# estimate lag via master_link_down_since / master_last_io_seconds_ago
master_last_io=$(${REDIS_CLI} -h "${rhost}" -p "${rport}" INFO replication 2>/dev/null \
        | grep -E '^master_last_io_seconds_ago' | cut -d: -f2 | tr -d '[:space:]' || echo "999999")
log "master_last_io_seconds_ago on replica: ${master_last_io}"
if [[ "${master_last_io:-999999}" -gt "${MAX_LAG_SECONDS}" ]]; then
    die "RPO risk: master_last_io ${master_last_io}s > ${MAX_LAG_SECONDS}s. Aborting failover to avoid stale data."
fi

# 3. Issue CLUSTER FAILOVER on the replica (promote it to master)
if [[ "${DRY_RUN}" != "1" ]]; then
    log "Issuing CLUSTER FAILOVER ${FORCE_FLAG} on ${DR_REPLICA_NODE}"
    if [[ -n "${FORCE_FLAG}" ]]; then
        ${REDIS_CLI} -h "${rhost}" -p "${rport}" CLUSTER FAILOVER TAKEOVER \
            || die "CLUSTER FAILOVER TAKEOVER failed"
    else
        # retry graceful a few times, then force
        if ! ${REDIS_CLI} -h "${rhost}" -p "${rport}" CLUSTER FAILOVER; then
            log "Graceful failover failed, retrying with FORCE"
            sleep 2
            ${REDIS_CLI} -h "${rhost}" -p "${rport}" CLUSTER FAILOVER FORCE \
                || die "CLUSTER FAILOVER FORCE failed"
        fi
    fi
else
    log "[dry-run] would issue CLUSTER FAILOVER ${FORCE_FLAG} on ${DR_REPLICA_NODE}"
fi

# 4. Cluster integrity check
log "Running CLUSTER NODES + CLUSTER INFO integrity check..."
if [[ "${DRY_RUN}" != "1" ]]; then
    ${REDIS_CLI} -h "${rhost}" -p "${rport}" CLUSTER INFO | tee -a "${LOG}"
    ${REDIS_CLI} -h "${rhost}" -p "${rport}" CLUSTER NODES > "${CLUSTER_NODES_FILE}.post" 2>/dev/null || true
    cluster_state=$(${REDIS_CLI} -h "${rhost}" -p "${rport}" CLUSTER INFO 2>/dev/null \
                    | grep '^cluster_state' | cut -d: -f2 | tr -d '[:space:]' || echo "fail")
    [[ "${cluster_state}" == "ok" ]] || die "cluster_state=${cluster_state} after failover — investigate"
    log "Cluster state OK. Nodes dumped to ${CLUSTER_NODES_FILE}.post"
fi

# 5. Reshard note (manual follow-up if slots were orphaned)
log "NOTE: If old master had slots and did not gracefully hand them off, run reshard:"
log "  redis-cli --cluster reshard ${rhost}:${rport}"
log "  Reassign orphaned slots from downed master to the new master ${DR_REPLICA_NODE}."
log "  Verify with: redis-cli --cluster check ${rhost}:${rport}"
log "Redis Cluster failover COMPLETE."
exit 0
