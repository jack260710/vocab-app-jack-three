package com.wordbuddy.auth.config;

import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.ThreadPoolBulkheadConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Resilience4j 配置。
 * <p>
 * Loop Engineering - 网络分区：
 * 针对下游服务调用统一配置熔断器、隔离仓、超时限制与重试，避免网络分区导致线程堆积与雪崩。
 * <ul>
 *   <li>{@link #circuitBreakerConfig}：失败率 &gt;=50% 触发熔断，10s 半开探测，慢调用 3s 计入失败；</li>
 *   <li>{@link #bulkheadConfig}：信号量隔离，并发上限 50，等待队列 200，超限立即拒绝；</li>
 *   <li>{@link #threadPoolBulkheadConfig}：线程池隔离（用于阻塞式下游）；</li>
 *   <li>{@link #timeLimiterConfig}：调用 5s 超时；</li>
 *   <li>{@link #retryConfig}：3 次指数退避重试（1s/2s/4s），与幂等键配合保证安全重试。</li>
 * </ul>
 * 写操作必须携带幂等键（见 shared {@code @Idempotent}），重试才不会产生重复副作用。
 */
@Slf4j
@Configuration
public class Resilience4jConfig {

    @Bean
    public CircuitBreakerConfig circuitBreakerConfig() {
        return CircuitBreakerConfig.custom()
                .failureRateThreshold(50.0f)
                .slowCallRateThreshold(60.0f)
                .slowCallDurationThreshold(Duration.ofSeconds(3))
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .slidingWindowSize(100)
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .minimumNumberOfCalls(20)
                .permittedNumberOfCallsInHalfOpenState(10)
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .build();
    }

    @Bean
    public BulkheadConfig bulkheadConfig() {
        return BulkheadConfig.custom()
                .maxConcurrentCalls(50)
                .maxWaitDuration(Duration.ofMillis(500))
                .build();
    }

    @Bean
    public ThreadPoolBulkheadConfig threadPoolBulkheadConfig() {
        return ThreadPoolBulkheadConfig.custom()
                .maxThreadPoolSize(50)
                .coreThreadPoolSize(10)
                .queueCapacity(200)
                .keepAliveDuration(Duration.ofSeconds(20))
                .build();
    }

    @Bean
    public TimeLimiterConfig timeLimiterConfig() {
        return TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(5))
                .cancelRunningFuture(true)
                .build();
    }

    @Bean
    public RetryConfig retryConfig() {
        // 指数退避：1s -> 2s -> 4s，共 3 次重试
        IntervalFunction interval = IntervalFunction.ofExponentialRandomBackoff(
                Duration.ofSeconds(1).toMillis(), 2.0d, 0.5d);
        return RetryConfig.custom()
                .maxAttempts(4) // 1 次初始 + 3 次重试
                .intervalFunction(interval)
                .retryExceptions(java.io.IOException.class,
                        java.util.concurrent.TimeoutException.class,
                        org.springframework.web.client.ResourceAccessException.class)
                .ignoreExceptions(java.lang.IllegalArgumentException.class)
                .build();
    }
}
