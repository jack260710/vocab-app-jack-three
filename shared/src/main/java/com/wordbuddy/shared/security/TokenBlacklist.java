package com.wordbuddy.shared.security;

import com.wordbuddy.shared.constant.RedisKeys;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * Access token 黑名单（登出/踢人时写入）。基于 Redis，TTL 与 token 剩余有效期一致。
 * <p>
 * 网关与各服务在鉴权时调用 {@link #isBlacklisted(String)} 拦截已登出的令牌。
 */
public class TokenBlacklist {

    private final StringRedisTemplate redis;

    public TokenBlacklist(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * 把 access token 加入黑名单。
     *
     * @param token      access token 原文（或其 jti 哈希）
     * @param ttlSeconds 剩余有效期，过期后自动清理
     */
    public void blacklist(String token, long ttlSeconds) {
        if (token == null || ttlSeconds <= 0) {
            return;
        }
        redis.opsForValue().set(keyOf(token), "1", Duration.ofSeconds(ttlSeconds));
    }

    public boolean isBlacklisted(String token) {
        if (token == null) {
            return false;
        }
        Boolean exist = redis.hasKey(keyOf(token));
        return Boolean.TRUE.equals(exist);
    }

    public void remove(String token) {
        if (token != null) {
            redis.delete(keyOf(token));
        }
    }

    private String keyOf(String token) {
        return RedisKeys.TOKEN_BLACKLIST + Integer.toHexString(token.hashCode());
    }
}
