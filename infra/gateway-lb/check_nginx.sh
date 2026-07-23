#!/bin/bash
# =============================================================================
# WordBuddy 词伴 — keepalived nginx liveness check
# File: /etc/keepalived/check_nginx.sh
# Called every 2s by keepalived vrrp_script chk_nginx.
# Exit 0 = healthy, exit 1 = unhealthy (triggers weight -20 -> failover).
# =============================================================================
set -euo pipefail

HEALTH_URL="https://127.0.0.1/healthz"
TIMEOUT=3
RETRIES=1

check() {
    curl -sk --max-time "${TIMEOUT}" "${HEALTH_URL}" >/dev/null 2>&1
}

if check; then
    exit 0
fi

# one retry to ride through a transient blip
sleep 1
if check; then
    exit 0
fi

# nginx is not responding to TLS healthz — declare unhealthy
echo "$(date -Is) [chk_nginx] FAIL: ${HEALTH_URL} unreachable" >&2
exit 1
