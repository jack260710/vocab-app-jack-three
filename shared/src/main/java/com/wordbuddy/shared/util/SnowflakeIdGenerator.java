package com.wordbuddy.shared.util;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 雪花算法 ID 生成器。
 * <p>
 * 结构：1bit 符号 + 41bit 毫秒时间戳 + 10bit 工作机器 + 12bit 序列。
 * 每个服务实例传入唯一 workerId（0~1023），避免冲突。
 */
public final class SnowflakeIdGenerator {

    private static final long EPOCH = 1704067200000L; // 2024-01-01 00:00:00 UTC
    private static final long WORKER_BITS = 10L;
    private static final long SEQ_BITS = 12L;
    private static final long MAX_WORKER = ~(-1L << WORKER_BITS); // 1023
    private static final long MAX_SEQ = ~(-1L << SEQ_BITS);       // 4095
    private static final long WORKER_SHIFT = SEQ_BITS;
    private static final long TIMESTAMP_SHIFT = SEQ_BITS + WORKER_BITS;

    private final long workerId;
    private long lastTimestamp = -1L;
    private long sequence = 0L;
    private final AtomicLong fallback = new AtomicLong(1);

    public SnowflakeIdGenerator(long workerId) {
        if (workerId < 0 || workerId > MAX_WORKER) {
            throw new IllegalArgumentException("workerId must be in [0," + MAX_WORKER + "]");
        }
        this.workerId = workerId;
    }

    public synchronized long nextId() {
        long now = System.currentTimeMillis();
        if (now < lastTimestamp) {
            // 时钟回拨：用 fallback 递增序列兜底，避免重复
            return fallback.getAndIncrement();
        }
        if (now == lastTimestamp) {
            sequence = (sequence + 1) & MAX_SEQ;
            if (sequence == 0L) {
                while (now <= lastTimestamp) {
                    now = System.currentTimeMillis();
                }
            }
        } else {
            sequence = 0L;
        }
        lastTimestamp = now;
        return ((now - EPOCH) << TIMESTAMP_SHIFT)
                | (workerId << WORKER_SHIFT)
                | sequence;
    }

    public String nextIdStr() {
        return Long.toString(nextId());
    }
}
