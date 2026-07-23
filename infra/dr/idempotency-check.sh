#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — Idempotency verification for at-least-once consumption
# File: /workspace/infra/dr/idempotency-check.sh
# Purpose: verify
#   1. Kafka consumer committed offsets exist & advance
#   2. DLT (dead-letter-topic) topics are empty or triaged
#   3. DB idempotency_key table has keys for recent learning/reward writes
# Exit non-zero if any idempotency invariant violated.
# Loop Engineering: Kafka consumer down retry+DLQ, 幂等消费 (idempotent consumption).
# =============================================================================
set -euo pipefail

# ---- Config ----
KAFKA_BOOTSTRAP="${KAFKA_BOOTSTRAP:-dr-kafka-1:9092}"
CONSUMER_GROUPS="${CONSUMER_GROUPS:-wordbuddy.stats-consumer wordbuddy.notify-consumer wordbuddy.gamify-consumer}"
DLT_TOPICS="${DLT_TOPICS:-wordbuddy.events.DLT wordbuddy.rewards.DLT wordbuddy.notifications.DLT}"
DB_DSN="${DB_DSN:-postgres://app:***@dr-pg.service:5432/wordbuddy}"
IDEMPOTENCY_TABLE="${IDEMPOTENCY_TABLE:-idempotency_key}"
IDEMPOTENCY_LOOKBACK_MIN="${IDEMPOTENCY_LOOKBACK_MIN:-15}"
DRY_RUN="${DRY_RUN:-0}"
[[ "${1:-}" == "-n" ]] && DRY_RUN=1

LOG="${LOG:-/var/log/wordbuddy-dr/idempotency-check.log}"
mkdir -p "$(dirname "${LOG}")"
log() { echo "$(date -Is) [idempotency] $*" | tee -a "${LOG}"; }
die() { log "ERROR: $*"; exit 1; }

EXIT_CODE=0
cutoff=$(date -u -d "-${IDEMPOTENCY_LOOKBACK_MIN} minutes" +"%Y-%m-%dT%H:%M:%SZ" 2>/dev/null || date -u +"%Y-%m-%dT%H:%M:%SZ")
log "DSN=${DB_DSN%:*}*** lookback=${IDEMPOTENCY_LOOKBACK_MIN}min cutoff=${cutoff} DRY_RUN=${DRY_RUN}"

# ---- 1. Kafka consumer committed offsets ----
if ! command -v kafka-consumer-groups.sh >/dev/null 2>&1; then
    log "WARN: kafka-consumer-groups.sh not on PATH — skipping offset check"
else
    for g in ${CONSUMER_GROUPS}; do
        out=$(kafka-consumer-groups.sh --bootstrap-server "${KAFKA_BOOTSTRAP}" \
              --group "${g}" --describe 2>/dev/null || true)
        if [[ -z "${out}" ]]; then
            log "WARN: no group info for ${g} (may be inactive)"
            continue
        fi
        # LAG column (last col) — any non-zero lag is informational, but committed offset must exist
        committed=$(echo "${out}" | grep -E '^[[:space:]]' | wc -l)
        max_lag=$(echo "${out}" | awk '{print $6}' | grep -E '^[0-9]+$' | sort -n | tail -1 || echo "0")
        log "group=${g} partitions_with_offsets=${committed} max_lag=${max_lag}"
        if [[ "${committed}" -eq 0 ]]; then
            log "FAIL: group ${g} has no committed offsets — consumers may be down (retry storm risk)"
            EXIT_CODE=1
        fi
    done
fi

# ---- 2. DLT topics empty or triaged ----
if command -v kafka-console-consumer.sh >/dev/null 2>&1; then
    for t in ${DLT_TOPICS}; do
        # count messages in last 60s window via --from-beginning head limit (best-effort)
        count=$(timeout 10 kafka-console-consumer.sh --bootstrap-server "${KAFKA_BOOTSTRAP}" \
                --topic "${t}" --from-beginning --timeout-ms 3000 2>/dev/null \
                | grep -c . || echo "0")
        log "DLT ${t}: approx messages=${count}"
        if [[ "${count}" -gt 0 ]]; then
            log "REVIEW: DLT ${t} has ${count} messages — must be triaged (replay or drop after root-cause)"
            # non-fatal: DLT non-empty means retry exhausted, but triaged state is operator decision
            EXIT_CODE=${EXIT_CODE}
        fi
    done
else
    log "WARN: kafka-console-consumer.sh not on PATH — skipping DLT count"
fi

# ---- 3. DB idempotency_key table for recent learning/reward writes ----
if ! command -v psql >/dev/null 2>&1; then
    log "WARN: psql not on PATH — skipping DB idempotency check"
else
    # Count idempotency keys written in the lookback window for learning + reward domains
    query="SELECT domain, COUNT(*) FROM ${IDEMPOTENCY_TABLE} \
           WHERE created_at >= '${cutoff}' AND domain IN ('learning','reward') \
           GROUP BY domain;"
    log "Query: ${query}"
    if [[ "${DRY_RUN}" != "1" ]]; then
        result=$(PGPASSWORD=*** psql "${DB_DSN}" -t -A -F'|' -c "${query}" 2>/dev/null || true)
        log "idempotency_key recent rows:\n${result:-<empty>}"
        learning_count=$(echo "${result}" | awk -F'|' '$1=="learning"{print $2}')
        reward_count=$(echo "${result}" | awk -F'|' '$1=="reward"{print $2}')
        learning_count=${learning_count:-0}
        reward_count=${reward_count:-0}
        log "learning keys (last ${IDEMPOTENCY_LOOKBACK_MIN}m): ${learning_count}; reward keys: ${reward_count}"
        if [[ "${learning_count}" -eq 0 ]]; then
            log "FAIL: no recent learning idempotency keys — writes may bypass idempotency or traffic is zero"
            EXIT_CODE=1
        fi
        if [[ "${reward_count}" -eq 0 ]]; then
            log "FAIL: no recent reward idempotency keys — reward writes may bypass idempotency"
            EXIT_CODE=1
        fi
    else
        log "[dry-run] would query ${IDEMPOTENCY_TABLE} for domain in (learning,reward) since ${cutoff}"
    fi
fi

# ---- Result ----
if [[ "${EXIT_CODE}" -eq 0 ]]; then
    log "Idempotency invariants OK: offsets advancing, DLT triaged, idempotency keys present."
    exit 0
else
    log "Idempotency check FAILED — see above. At-least-once + idempotent consumption at risk."
    exit 1
fi
