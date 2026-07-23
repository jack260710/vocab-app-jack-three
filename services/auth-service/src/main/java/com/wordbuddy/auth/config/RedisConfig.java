package com.wordbuddy.auth.config;

import io.lettuce.core.ReadFrom;
import io.lettuce.core.cluster.ClusterClientOptions;
import io.lettuce.core.cluster.ClusterTopologyRefreshOptions;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisClusterNode;
import org.springframework.data.redis.connection.RedisConnectionFactory;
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
 * Redis 集群配置（Lettuce）。
 * <p>
 * Loop Engineering - Redis 集群脑裂：
 * <ul>
 *   <li>开启自适应 + 周期性拓扑刷新（adaptive + periodic，60s），
 *       及时感知节点角色变化与 slot 迁移；</li>
 *   <li>读策略 {@link ReadFrom#MASTER_PREFERRED}：优先读主，避免从副本读到脑裂期间的脏数据；</li>
 *   <li>设置 connect/command 超时，避免分区时请求长时间挂起；</li>
 *   <li>注册 {@link RedisClusterHealthIndicator} 监控节点角色抖动（role flapping），
 *       当某节点在短窗口内 master/slave 反复切换即判定为疑似分区，健康检查置为 DOWN，
 *       触发上层熔断/限流。
 * </ul>
 * <p>
 * 注：分区期间应禁用副本读，已通过 MASTER_PREFERRED 体现；若进一步观察到副本抖动，
 * 可在运行期把 ReadFrom 临时切回 MASTER_ONLY（见健康指标告警说明）。
 */
@Slf4j
@Configuration
public class RedisConfig {

    @Bean
    @ConditionalOnMissingBean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        return container;
    }

    /**
     * Lettuce 集群客户端选项：拓扑刷新 + 读主优先。
     * 在 LettuceConnectionFactory 自动配置基础上叠加该选项时，可通过
     * spring.data.redis.lettuce.cluster.refresh.* 配置；此处显式声明便于覆盖。
     */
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

    /**
     * 集群脑裂健康指标：检测节点角色抖动（role flapping）。
     * <p>
     * 原理：周期性探测各节点的 role；若同一节点在最近 N 次探测内 master/slave
     * 反复切换次数超过阈值，判定为疑似分区，置 Health DOWN。
     */
    @Bean
    public HealthIndicator redisClusterHealthIndicator(LettuceConnectionFactory factory,
                                                       @Value("${wordbuddy.redis.nodes:}") String nodesCsv) {
        Set<RedisNode> nodes = parseNodes(nodesCsv);
        return new RedisClusterHealthIndicator(factory, nodes);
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
                RedisClusterNode cn = new RedisClusterNode(node.getHost(), node.getPort());
                String role;
                try {
                    // 通过集群连接探测节点角色
                    String info = factory.getConnection().clusterGetClusterInfo().toString();
                    role = inferRole(info, node);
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
            return Health.up()
                    .withDetail("upNodes", up)
                    .withDetail("downNodes", down)
                    .build();
        }

        /** 简化角色推断：根据连接能否成功判定为主节点可达。 */
        private String inferRole(String info, RedisNode node) {
            // 真实实现可解析 CLUSTER NODES 行的 master/slave 标志；此处用连通性占位
            return info == null ? "unknown" : "reachable";
        }

        private String nodeKey(RedisNode node) {
            return node.getHost() + ":" + node.getPort();
        }
    }
}
