package com.wordbuddy.auth.config;

import com.wordbuddy.shared.audit.AuditLogger;
import com.wordbuddy.shared.constant.SecurityConstants;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.security.AesUtil;
import com.wordbuddy.shared.security.BcryptPepperPasswordEncoder;
import com.wordbuddy.shared.security.HmacSigner;
import com.wordbuddy.shared.security.JwtUtil;
import com.wordbuddy.shared.security.TokenBlacklist;
import com.wordbuddy.shared.web.AuditFilter;
import com.wordbuddy.shared.web.RequestContextFilter;
import com.wordbuddy.shared.web.SignatureVerifyFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Web 安全配置：JWT 工具、HMAC 签名验签过滤器、审计过滤器、加密工具装配。
 * <p>
 * 不引入 spring-security（按需后续再加），本类用过滤器链实现：
 * <ol>
 *   <li>{@link RequestContextFilter}（shared 自动注册）注入 traceId；</li>
 *   <li>{@link SignatureVerifyFilter} 校验请求签名，网关入口放行、内部/直连强校验；</li>
 *   <li>{@link AuditFilter} 记录鉴权与写操作审计。</li>
 * </ol>
 */
@Configuration
public class WebSecurityConfig {

    @Bean
    @ConditionalOnMissingBean
    public JwtUtil jwtUtil(@Value("${" + SecurityConstants.ENV_JWT_SECRET + "}") String secret) {
        return new JwtUtil(secret);
    }

    @Bean
    @ConditionalOnMissingBean
    public HmacSigner hmacSigner(@Value("${" + SecurityConstants.ENV_HMAC_SECRET + "}") String secret) {
        return new HmacSigner(secret);
    }

    @Bean
    @ConditionalOnMissingBean
    public AesUtil aesUtil(@Value("${" + SecurityConstants.ENV_AES_KEY + "}") String key) {
        return new AesUtil(key);
    }

    @Bean
    @ConditionalOnMissingBean
    public BcryptPepperPasswordEncoder passwordEncoder(
            @Value("${" + SecurityConstants.ENV_BCRYPT_PEPPER + "}") String pepper) {
        return new BcryptPepperPasswordEncoder(pepper);
    }

    @Bean
    @ConditionalOnMissingBean
    public TokenBlacklist tokenBlacklist(StringRedisTemplate redisTemplate) {
        return new TokenBlacklist(redisTemplate);
    }

    @Bean
    public AuditLogger auditLogger(org.springframework.kafka.core.KafkaTemplate<String, String> kafkaTemplate) {
        return new AuditLogger(kafkaTemplate, ServiceConstants.SVC_AUTH);
    }

    @Bean
    public SignatureVerifyFilter signatureVerifyFilter(HmacSigner hmacSigner,
                                                       @Value("${wordbuddy.signature.verify-gateway:false}") boolean verifyGateway) {
        return new SignatureVerifyFilter(hmacSigner, verifyGateway);
    }

    @Bean
    public FilterRegistrationBean<SignatureVerifyFilter> signatureFilterRegistration(
            SignatureVerifyFilter filter) {
        FilterRegistrationBean<SignatureVerifyFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        reg.addUrlPatterns("/*");
        return reg;
    }

    @Bean
    public AuditFilter auditFilter(AuditLogger auditLogger) {
        return new AuditFilter(auditLogger);
    }

    @Bean
    public FilterRegistrationBean<AuditFilter> auditFilterRegistration(AuditFilter auditFilter) {
        FilterRegistrationBean<AuditFilter> reg = new FilterRegistrationBean<>(auditFilter);
        reg.setOrder(Ordered.HIGHEST_PRECEDENCE + 30);
        reg.addUrlPatterns("/*");
        return reg;
    }
}
