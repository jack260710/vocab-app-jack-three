package com.wordbuddy.shared.idempotency;

import com.wordbuddy.shared.constant.RedisKeys;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 幂等注解。基于 Redis 实现请求级幂等，覆盖学习记录创建、奖励变更等写操作。
 * <p>
 * 用法：标注在 Controller 方法或 Service 方法上。幂等键来源优先级：
 * <ol>
 *   <li>请求头 {@code X-Idempotency-Key}</li>
 *   <li>SpEL 表达式 {@link #key()}（可引用方法入参，如 {@code #req.traceId}）</li>
 *   <li>方法签名 + 参数哈希</li>
 * </ol>
 * 重复请求直接返回首次结果（缓存），不再执行业务。TTL 默认 24 小时。
 *
 * @see IdempotentAspect
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    /** 幂等键 SpEL，可引用方法参数。空表示用头/参数哈希。 */
    String key() default "";

    /** Key 前缀，默认统一前缀。 */
    String prefix() default RedisKeys.IDEMPOTENT;

    /** 有效期（秒），默认 24 小时。 */
    long ttlSeconds() default RedisKeys.IDEMPOTENT_TTL_SECONDS;

    /** 命中幂等时是否抛出 {@code BizException(IDEMPOTENT_REJECT)}；false=返回首次结果。 */
    boolean rejectOnHit() default false;
}
