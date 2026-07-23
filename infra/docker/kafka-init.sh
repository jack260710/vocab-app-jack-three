#!/bin/sh
# ============================================================
# 词伴 WordBuddy - Kafka Topic 初始化
# 幂等：忽略 topic 已存在错误
# 核心业务 Topic + 各自的 .DLT 死信 Topic
# replication-factor=3, partitions=6
# ============================================================
set -eu

BOOTSTRAP="${KAFKA_BOOTSTRAP:-kafka-1:9092,kafka-2:9092,kafka-3:9092}"
RF="3"
PART="6"

# 业务核心 Topic 列表（每个业务 Topic 配套一个 .DLT）
TOPICS="
learning-record
review-task
reward-change
audit-log
notification
leaderboard-event
user-event
word-event
recommendation-event
statistics-event
"

create_topic() {
    name="$1"
    echo "==> 创建 topic: ${name} (rf=${RF}, partitions=${PART})"
    # 幂等：若 topic 已存在则忽略错误
    kafka-topics.sh --bootstrap-server "${BOOTSTRAP}" \
        --create --if-not-exists \
        --topic "${name}" \
        --partitions "${PART}" \
        --replication-factor "${RF}" || echo "    (已存在或忽略) ${name}"

    # 配置保留策略：业务 7 天，死信 30 天
    retention_ms="604800000"
    case "${name}" in
        *.DLT) retention_ms="2592000000" ;;
    esac

    kafka-configs.sh --bootstrap-server "${BOOTSTRAP}" \
        --entity-type topics --entity-name "${name}" \
        --alter --add-config "retention.ms=${retention_ms},segment.bytes=1073741824,compression.type=producer" \
        >/dev/null 2>&1 || true
}

echo "========================================"
echo " WordBuddy Kafka Topic 初始化"
echo " Bootstrap: ${BOOTSTRAP}"
echo "========================================"

# 等待 broker 就绪
echo "==> 等待 Kafka 集群就绪..."
for i in $(seq 1 30); do
    if kafka-broker-api-versions.sh --bootstrap-server "${BOOTSTRAP}" >/dev/null 2>&1; then
        echo "    Kafka 就绪"
        break
    fi
    echo "    重试 ${i}/30 ..."
    sleep 5
done

# 创建核心业务 Topic 及其 .DLT
for t in ${TOPICS}; do
    create_topic "${t}"
    create_topic "${t}.DLT"
done

echo "========================================"
echo " 已创建 Topic 列表:"
kafka-topics.sh --bootstrap-server "${BOOTSTRAP}" --list | sort
echo "========================================"
echo " Kafka Topic 初始化完成"
