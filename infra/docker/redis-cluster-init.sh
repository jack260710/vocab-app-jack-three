#!/bin/sh
# ============================================================
# 词伴 WordBuddy - Redis Cluster 初始化
# 形成 3 主 3 从集群（3 master + 3 slave）
# 幂等：若集群已建立则跳过
# ============================================================
set -eu

NODES="127.0.0.1:7000 127.0.0.1:7001 127.0.0.1:7002 127.0.0.1:7003 127.0.0.1:7004 127.0.0.1:7005"

echo "========================================"
echo " WordBuddy Redis Cluster 初始化"
echo "========================================"

# 检查集群是否已建立（节点 7000 是否已分配 slot）
if redis-cli -p 7000 cluster info 2>/dev/null | grep -q "cluster_state:ok"; then
    NODE_COUNT=$(redis-cli -p 7000 cluster nodes 2>/dev/null | grep -c "master\|slave" || echo "0")
    if [ "${NODE_COUNT}" -ge 6 ]; then
        echo "==> Redis 集群已建立（${NODE_COUNT} 节点在线），跳过初始化"
        redis-cli -p 7000 cluster nodes
        exit 0
    fi
fi

echo "==> 创建 3 主 3 从集群..."
# 自动输入 yes 确认集群建立
echo yes | redis-cli --cluster create ${NODES} --cluster-replicas 1

echo "==> 等待集群状态收敛..."
for i in $(seq 1 20); do
    STATE=$(redis-cli -p 7000 cluster info 2>/dev/null | grep "cluster_state:" | cut -d: -f2 | tr -d '\r' || echo "fail")
    if [ "${STATE}" = "ok" ]; then
        echo "    集群状态: ok"
        break
    fi
    echo "    重试 ${i}/20, state=${STATE}"
    sleep 2
done

echo "========================================"
echo " 集群节点信息:"
redis-cli -p 7000 cluster nodes
echo "========================================"
echo " 集群信息:"
redis-cli -p 7000 cluster info
echo "========================================"
echo " Redis Cluster 初始化完成"
