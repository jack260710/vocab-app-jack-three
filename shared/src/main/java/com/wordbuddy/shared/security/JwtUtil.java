package com.wordbuddy.shared.security;

import com.wordbuddy.shared.constant.SecurityConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 工具：access token 15 分钟、refresh token 7 天，HS256。
 * <p>
 * 密钥来自环境变量 {@code JWT_SECRET}，启动时若缺失则抛出 IllegalStateException（fail-fast）。
 */
public final class JwtUtil {

    private final SecretKey key;

    public JwtUtil(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must be set and >= 32 bytes for HS256");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** 签发 access token。 */
    public String generateAccess(String userId, String role, String client) {
        return build(userId, role, client, SecurityConstants.TOKEN_TYPE_ACCESS,
                SecurityConstants.ACCESS_TOKEN_TTL_MS);
    }

    /** 签发 refresh token。 */
    public String generateRefresh(String userId, String role, String client) {
        return build(userId, role, client, SecurityConstants.TOKEN_TYPE_REFRESH,
                SecurityConstants.REFRESH_TOKEN_TTL_MS);
    }

    private String build(String userId, String role, String client, String tokenType, long ttlMs) {
        Date now = new Date();
        Map<String, Object> claims = new HashMap<>();
        claims.put(SecurityConstants.JWT_CLAIM_USER_ID, userId);
        claims.put(SecurityConstants.JWT_CLAIM_ROLE, role);
        claims.put(SecurityConstants.JWT_CLAIM_CLIENT, client);
        claims.put(SecurityConstants.JWT_CLAIM_TOKEN_TYPE, tokenType);
        return Jwts.builder()
                .claims(claims)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMs))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /** 解析并校验 token；过期或非法返回 null。 */
    public Claims parse(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            return null;
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    public boolean isValid(String token) {
        return parse(token) != null;
    }

    public String getUserId(String token) {
        Claims c = parse(token);
        return c == null ? null : String.valueOf(c.get(SecurityConstants.JWT_CLAIM_USER_ID));
    }

    public String getRole(String token) {
        Claims c = parse(token);
        return c == null ? null : String.valueOf(c.get(SecurityConstants.JWT_CLAIM_ROLE));
    }

    public boolean isRefresh(String token) {
        Claims c = parse(token);
        return c != null && SecurityConstants.TOKEN_TYPE_REFRESH.equals(c.get(SecurityConstants.JWT_CLAIM_TOKEN_TYPE));
    }
}
