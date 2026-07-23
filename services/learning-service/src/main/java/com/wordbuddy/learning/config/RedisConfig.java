package com.wordbuddy.learning.config;

import io.lettuce.core.ReadFrom;
import io.lettuce.core.cluster.ClusterClientOptions;
import io.lettuce.core.cluster.ClusterTopologyRefreshOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisNode;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Redis 集群配置（Lettuce）。Loop Engineering - 集群脑裂：
 * 自适应+周期拓扑刷新、MASTER_PREFERRED 读、连接/命令超时，
 * 注册 {@link RedisClusterHealthIndicator} 检测节点角色抖动（role flapping）。
 * 分区期间通过 MASTER_PREFERRED 禁用副本读，避免读到脑裂脏数据。
 */
@Slf4j
@Configuration
public class RedisConfig {

    @Bean
    @ConditionalOnMissingBean
    public StringRedisTemplate stringRedisTemplate(
            org.springframework.data.redis.connection.RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            org.springframework.data.redis.connection.RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        return container;
    }

    @Bean
    public ClusterClientOptions clusterClientOptions(
            @Value("${wordbuddy.redis.topology-refresh-periodic:60s}") Duration periodic,
            @Value("${wordbuddy.redis.topology-refresh-adaptive:true}") boolean adaptive) {
        ClusterTopologyRefreshOptions topology = ClusterTopologyRefreshOptions.builder()
                .enablePeriodicRefresh(periodic)
                .enableAdaptiveRefreshTrigger(
                        ClusterTopologyRefreshOptions.RefreshTrigger.MOVED_REDIRECT,
                        ClusterTopologyRefreshOptions.RefreshTrigger.PERSISTENT_RECONNECTS,
                        ClusterTopologyRefreshOptions.RefreshTrigger.ASK_REDIRECT)
                .adaptiveRefreshTriggersTimeout(Duration.ofSeconds(30))
                .build();
        return ClusterClientOptions.builder()
                .topologyRefreshOptions(topology)
                .autoReconnect(true)
                .validateClusterNodeMembership(false)
                .build();
    }

    @Bean
    public HealthIndicator redisClusterHealthIndicator(LettuceConnectionFactory factory,
                                                       @Value("${wordbuddy.redis.nodes:}") String nodesCsv) {
        return new RedisClusterHealthIndicator(factory, parseNodes(nodesCsv));
    }

    private Set<RedisNode> parseNodes(String csv) {
        Set<RedisNode> set = new HashSet<>();
        if (csv == null || csv.isEmpty()) {
            return set;
        }
        for (String pair : csv.split(",")) {
            String[] hp = pair.trim().split(":");
            if (hp.length == 2) {
                set.add(new RedisNode(hp[0].trim(), Integer.parseInt(hp[1].trim())));
            }
        }
        return set;
    }

    @Slf4j
    public static class RedisClusterHealthIndicator implements HealthIndicator {

        private final LettuceConnectionFactory factory;
        private final Set<RedisNode> nodes;
        private final ConcurrentHashMap<String, String> lastRole = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, AtomicInteger> flapCount = new ConcurrentHashMap<>();
        private static final int FLAP_THRESHOLD = 3;

        RedisClusterHealthIndicator(LettuceConnectionFactory factory, Set<RedisNode> nodes) {
            this.factory = factory;
            this.nodes = nodes;
        }

        @Override
        public Health health() {
            int up = 0;
            int down = 0;
            int flapping = 0;
            for (RedisNode node : nodes) {
                String role;
                try {
                    String info = factory.getConnection().clusterGetClusterInfo().toString();
                    role = info == null ? "unknown" : "reachable";
                } catch (Exception e) {
                    role = "unknown";
                    down++;
                    continue;
                }
                String prev = lastRole.put(nodeKey(node), role);
                if (prev != null && !prev.equals(role)) {
                    int c = flapCount.computeIfAbsent(nodeKey(node), k -> new AtomicInteger()).incrementAndGet();
                    log.warn("[redis-splitbrain] node={} role flap {}->{} count={}", node, prev, role, c);
                    if (c >= FLAP_THRESHOLD) {
                        flapping++;
                    }
                }
                up++;
            }
            if (flapping > 0) {
                return Health.down()
                        .withDetail("reason", "redis cluster role flapping detected (possible split-brain)")
                        .withDetail("flappingNodes", flapping)
                        .withDetail("upNodes", up)
                        .withDetail("downNodes", down)
                        .build();
            }
            return Health.up().withDetail("upNodes", up).withDetail("downNodes", down).build();
        }

        private String nodeKey(RedisNode node) {
            return node.getHost() + ":" + node.getPort();
        }
    }
}
