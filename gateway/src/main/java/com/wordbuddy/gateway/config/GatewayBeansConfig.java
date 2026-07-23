package com.wordbuddy.gateway.config;

import com.wordbuddy.shared.constant.SecurityConstants;
import com.wordbuddy.shared.security.HmacSigner;
import com.wordbuddy.shared.security.JwtUtil;
import com.wordbuddy.shared.security.TokenBlacklist;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * 网关侧 Bean 装配：JWT 工具、HMAC 签名器、Token 黑名单。
 * 密钥全部来自环境变量，启动时缺失即 fail-fast。
 */
@Configuration
public class GatewayBeansConfig {

    @Bean
    @ConditionalOnMissingBean
    public JwtUtil jwtUtil(@Value("${${wordbuddy.jwt.secret-env:" + SecurityConstants.ENV_JWT_SECRET + "}:${"
            + SecurityConstants.ENV_JWT_SECRET + "}}") String secret) {
        return new JwtUtil(secret);
    }

    @Bean
    @ConditionalOnMissingBean
    public HmacSigner hmacSigner(@Value("${" + SecurityConstants.ENV_HMAC_SECRET + "}") String secret) {
        return new HmacSigner(secret);
    }

    @Bean
    @ConditionalOnMissingBean
    public TokenBlacklist tokenBlacklist(StringRedisTemplate redisTemplate) {
        return new TokenBlacklist(redisTemplate);
    }
}
