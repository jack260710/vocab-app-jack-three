package com.wordbuddy.gateway.filter;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.Tracer;
import com.alibaba.csp.sentinel.adapter.spring.webflux.callback.BlockRequestHandler;
import com.alibaba.csp.sentinel.adapter.spring.webflux.exception.SentinelBlockExceptionHandler;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.wordbuddy.shared.constant.RedisKeys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 网关限流过滤器：基于 Redis 滑动窗口 + Sentinel 双层防护。
 * <p>
 * 维度：按客户端 IP + 请求路径做令牌桶；超阈值返回 429。Sentinel 规则在 application.yml 配置，
 * 这里负责把请求包装到 Sentinel 资源中并降级处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter implements GlobalFilter, Ordered {

    private final StringRedisTemplate redis;
    private static final int LIMIT = 200;   // 每分钟每 IP+path 上限
    private static final Duration WINDOW = Duration.ofSeconds(60);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String ip = clientIp(request);
        String path = request.getURI().getPath();
        String bucket = RedisKeys.RATE_LIMIT + ip + ":" + path;

        Long count = redis.opsForValue().increment(bucket);
        if (count != null && count == 1L) {
            redis.expire(bucket, WINDOW);
        }
        if (count != null && count > LIMIT) {
            log.warn("[ratelimit] blocked ip={} path={} count={}", ip, path, count);
            return tooMany(exchange);
        }

        // Sentinel 资源包装，规则由 dashboard 下发
        Entry entry = null;
        try {
            entry = SphU.entry("gateway:" + path);
            return chain.filter(exchange);
        } catch (BlockException e) {
            log.warn("[sentinel] block resource=gateway:{} rule={}", path, e.getClass().getSimpleName());
            return tooMany(exchange);
        } finally {
            if (entry != null) {
                entry.exit();
            }
        }
    }

    @Override
    public int getOrder() {
        return -100;
    }

    private String clientIp(ServerHttpRequest request) {
        String ip = request.getHeaders().getFirst("X-Forwarded-For");
        if (ip != null && !ip.isEmpty()) {
            int comma = ip.indexOf(',');
            return comma > 0 ? ip.substring(0, comma).trim() : ip.trim();
        }
        ip = request.getHeaders().getFirst("X-Real-IP");
        return ip == null ? "unknown" : ip;
    }

    private Mono<Void> tooMany(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":429,\"message\":\"请求过于频繁，请稍后再试\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
