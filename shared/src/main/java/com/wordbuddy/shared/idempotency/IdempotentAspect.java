package com.wordbuddy.shared.idempotency;

import com.wordbuddy.shared.api.CommonResult;
import com.wordbuddy.shared.api.ResultCode;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.exception.BizException;
import com.wordbuddy.shared.util.JsonUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;

/**
 * 幂等切面。基于 Redis SETNX 实现首次执行结果缓存，重复请求命中后：
 * <ul>
 *   <li>{@code rejectOnHit=true} → 抛 {@link BizException}(IDEMPOTENT_REJECT)</li>
 *   <li>{@code rejectOnHit=false} → 直接返回首次缓存的结果</li>
 * </ul>
 * 覆盖学习记录与奖励变更等写操作，避免网络重试导致的重复写入。
 */
@Aspect
@Component
public class IdempotentAspect {

    private static final Logger log = LoggerFactory.getLogger(IdempotentAspect.class);
    private static final ExpressionParser PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer DISCOVERER = new DefaultParameterNameDiscoverer();

    private final StringRedisTemplate redis;

    @Autowired
    public IdempotentAspect(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint pjp, Idempotent idempotent) throws Throwable {
        String idemKey = resolveKey(pjp, idempotent);
        String redisKey = idempotent.prefix() + idemKey;

        // 用 SETNX 占位；若已存在，标记为执行中并继续
        Boolean absent = redis.opsForValue().setIfAbsent(redisKey + ":lock", "1",
                Duration.ofSeconds(idempotent.ttlSeconds()));
        if (Boolean.FALSE.equals(absent)) {
            // 命中幂等：尝试读取首次结果
            String cached = redis.opsForValue().get(redisKey + ":result");
            if (cached != null) {
                log.info("[idempotent] hit key={} cached", idemKey);
                if (idempotent.rejectOnHit()) {
                    throw new BizException(ResultCode.IDEMPOTENT_REJECT);
                }
                return JsonUtils.fromJson(cached, Object.class);
            }
            // 首次请求仍在执行中（未完成），直接拒绝重复触发
            log.warn("[idempotent] in-flight duplicate key={}", idemKey);
            if (idempotent.rejectOnHit()) {
                throw new BizException(ResultCode.IDEMPOTENT_REJECT);
            }
            return CommonResult.failed(ResultCode.IDEMPOTENT_REJECT, "请求正在处理中，请勿重复提交");
        }

        Object result;
        try {
            result = pjp.proceed();
        } catch (Throwable ex) {
            // 执行失败：清理锁，允许重试
            redis.delete(redisKey + ":lock");
            throw ex;
        }
        // 缓存首次结果
        try {
            redis.opsForValue().set(redisKey + ":result", JsonUtils.toJson(result),
                    Duration.ofSeconds(idempotent.ttlSeconds()));
        } catch (Exception e) {
            log.warn("[idempotent] cache result failed key={}", idemKey, e);
        }
        return result;
    }

    private String resolveKey(ProceedingJoinPoint pjp, Idempotent idempotent) {
        // 1. 请求头 X-Idempotency-Key
        HttpServletRequest req = currentRequest();
        if (req != null) {
            String header = req.getHeader(ServiceConstants.HEADER_IDEMPOTENCY_KEY);
            if (header != null && !header.isEmpty()) {
                return header;
            }
        }
        // 2. SpEL 表达式
        MethodSignature ms = (MethodSignature) pjp.getSignature();
        Method method = ms.getMethod();
        if (!idempotent.key().isEmpty()) {
            StandardEvaluationContext ctx = new MethodBasedEvaluationContext(
                    pjp.getTarget(), method, pjp.getArgs(), DISCOVERER);
            Object val = PARSER.parseExpression(idempotent.key()).getValue(ctx);
            if (val != null) {
                return String.valueOf(val);
            }
        }
        // 3. 方法签名 + 参数哈希
        int hash = Objects.hash(method.toGenericString(), Arrays.deepHashCode(pjp.getArgs()));
        return Integer.toHexString(hash);
    }

    private HttpServletRequest currentRequest() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            return sra.getRequest();
        }
        return null;
    }
}
