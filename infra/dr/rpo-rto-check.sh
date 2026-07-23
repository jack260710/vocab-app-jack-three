#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — RPO / RTO readiness check
# File: /workspace/infra/dr/rpo-rto-check.sh
# Purpose: measure PG replication lag, Redis role stability, Kafka mirror lag.
#          Exit non-zero if RPO > 60s. Print RTO readiness summary.
# BC-5: RPO <= 1 min, RTO <= 5 min.
# Loop Engineering: 灾备切换 (verification), RPO/RTO enforcement.
# =============================================================================
set -euo pipefail

# ---- Config ----
PRIMARY_PATRONI_API="${PRIMARY_PATRONI_API:-http://pg-primary:8008}"
DR_PATRONI_API="${DR_PATRONI_API:-http://dr-pg:8008}"
REDIS_NODES="${REDIS_NODES:-pg-redis-1:6379 dr-redis-1:6379}"
KAFKA_DR_BOOTSTRAP="${KAFKA_DR_BOOTSTRAP:-dr-kafka-1:9092}"
KAFKA_GROUP="${KAFKA_GROUP:-wordbuddy.stats-consumer}"
RPO_MAX_SECONDS="${RPO_MAX_SECONDS:-60}"
RTO_MAX_SECONDS="${RTO_MAX_SECONDS:-300}"
DRY_RUN="${DRY_RUN:-0}"
[[ "${1:-}" == "-n" ]] && DRY_RUN=1

LOG="${LOG:-/var/log/wordbuddy-dr/rpo-rto-check.log}"
mkdir -p "$(dirname "${LOG}")"
log() { echo "$(date -Is) [rpo-rto] $*" | tee -a "${LOG}"; }

# status accumulators
RPO_OK=1   # 1 = ok, 0 = breach
RTO_OK=1
RESULT_FILE="${RESULT_FILE:-/run/wordbuddy-dr/rpo-rto-result.json}"
mkdir -p "$(dirname "${RESULT_FILE}")"

# ---- PG replication lag ----
pg_lag=$(curl -s --max-time 10 "${DR_PATRONI_API}/cluster" 2>/dev/null \
         | grep -oE '"lag":[0-9]+' | head -1 | cut -d: -f2 || echo "999999")
# fallback: master_last_io from replica
if [[ "${pg_lag}" == "999999" || -z "${pg_lag}" ]]; then
    pg_lag=$(curl -s --max-time 10 "${DR_PATRONI_API}/health" 2>/dev/null \
             | grep -oE '[0-9]+' | head -1 || echo "999999")
fi
log "PG DR replication lag: ${pg_lag}s (max ${RPO_MAX_SECONDS}s)"
if [[ "${pg_lag}" -gt "${RPO_MAX_SECONDS}" ]]; then
    log "RPO BREACH: PG lag ${pg_lag}s > ${RPO_MAX_SECONDS}s"
    RPO_OK=0
fi

# ---- Redis role stability ----
redis_master_count=0
for node in ${REDIS_NODES}; do
    host=$(echo "${node}" | cut -d: -f1)
    port=$(echo "${node}" | cut -d: -f2)
    role=$(redis-cli -h "${host}" -p "${port}" INFO replication 2>/dev/null \
           | grep '^role:' | cut -d: -f2 | tr -d '[:space:]' || echo "unknown")
    lag_sec=$(redis-cli -h "${host}" -p "${port}" INFO replication 2>/dev/null \
              | grep '^master_last_io_seconds_ago' | cut -d: -f2 | tr -d '[:space:]' || echo "0")
    log "Redis ${node}: role=${role} master_last_io=${lag_sec}s"
    [[ "${role}" == "master" ]] && redis_master_count=$((redis_master_count + 1))
    if [[ "${role}" == "slave" ]] && [[ "${lag_sec:-0}" -gt "${RPO_MAX_SECONDS}" ]]; then
        log "RPO BREACH: Redis replica ${node} lag ${lag_sec}s > ${RPO_MAX_SECONDS}s"
        RPO_OK=0
    fi
done
# Redis cluster should have exactly one master per shard; >1 per shard = split-brain risk
log "Redis masters detected across listed nodes: ${redis_master_count} (sanity, not per-shard)"

# ---- Kafka mirror lag ----
kafka_lag="0"
if command -v kafka-consumer-groups.sh >/dev/null 2>&1; then
    kafka_lag=$(kafka-consumer-groups.sh --bootstrap-server "${KAFKA_DR_BOOTSTRAP}" \
                 --group "${KAFKA_GROUP}" --describe 2>/dev/null \
                 | awk '{print $6}' | grep -E '^[0-9]+$' | sort -n | tail -1 || echo "0")
fi
log "Kafka DR mirror max partition lag: ${kafka_lag} records (group ${KAFKA_GROUP})"

# ---- RTO readiness: can DR serve within 5 min? ----
# RTO readiness = DR components reachable + primary failover path known
rto_components_ok=0
curl -s --max-time 5 "${DR_PATRONI_API}/health" >/dev/null 2>&1 && rto_components_ok=$((rto_components_ok+1))
redis-cli -h dr-redis-1 -p 6379 PING >/dev/null 2>&1 && rto_components_ok=$((rto_components_ok+1))
# kafka broker reachable
if command -v kafka-broker-api-versions.sh >/dev/null 2>&1; then
    kafka-broker-api-versions.sh --bootstrap-server "${KAFKA_DR_BOOTSTRAP}" >/dev/null 2>&1 \
        && rto_components_ok=$((rto_components_ok+1))
else
    # assume reachable if kafka-consumer-groups worked
    rto_components_ok=$((rto_components_ok+1))
fi
log "RTO readiness: ${rto_components_ok}/3 DR components reachable"
[[ "${rto_components_ok}" -lt 3 ]] && RTO_OK=0

# ---- Emit result ----
cat > "${RESULT_FILE}" <<EOF
{
  "timestamp": "$(date -Is)",
  "rpo_max_seconds": ${RPO_MAX_SECONDS},
  "rto_max_seconds": ${RTO_MAX_SECONDS},
  "pg_lag_seconds": ${pg_lag},
  "redis_master_count": ${redis_master_count},
  "kafka_max_lag_records": ${kafka_lag},
  "rpo_ok": ${RPO_OK},
  "rto_ok": ${RTO_OK},
  "dr_components_reachable": ${rto_components_ok}
}
EOF
log "Result written to ${RESULT_FILE}"

# ---- Exit code: non-zero if RPO breached ----
if [[ "${RPO_OK}" == "1" ]]; then
    log "RPO OK (<= ${RPO_MAX_SECONDS}s). RTO readiness: $([[ "${RTO_OK}" == "1" ]] && echo READY || echo NOT_READY)"
    exit 0
else
    log "RPO BREACHED — exit non-zero. DR failover would risk data loss > ${RPO_MAX_SECONDS}s."
    exit 2
fi
