package com.wordbuddy.gateway.filter;

import com.wordbuddy.shared.constant.SecurityConstants;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.security.JwtUtil;
import com.wordbuddy.shared.security.TokenBlacklist;
import com.wordbuddy.shared.util.TraceContext;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 全局鉴权过滤器。
 * <p>
 * 校验 Authorization 头中的 JWT（access token），通过 Redis 黑名单拦截已登出令牌，
 * 校验通过后把 userId/role 以头形式透传给下游服务；白名单路径放行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private final JwtUtil jwtUtil;
    private final TokenBlacklist tokenBlacklist;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        if (isPublic(path)) {
            return chain.filter(exchange);
        }

        HttpHeaders headers = request.getHeaders();
        String auth = headers.getFirst(SecurityConstants.JWT_HEADER);
        if (auth == null || !auth.startsWith(SecurityConstants.JWT_PREFIX)) {
            return unauthorized(exchange, "missing token");
        }
        String token = auth.substring(SecurityConstants.JWT_PREFIX.length()).trim();

        if (tokenBlacklist.isBlacklisted(token)) {
            return unauthorized(exchange, "token blacklisted");
        }
        Claims claims = jwtUtil.parse(token);
        if (claims == null) {
            return unauthorized(exchange, "token invalid or expired");
        }
        String userId = String.valueOf(claims.get(SecurityConstants.JWT_CLAIM_USER_ID));
        String role = String.valueOf(claims.get(SecurityConstants.JWT_CLAIM_ROLE));

        ServerHttpRequest mutated = request.mutate()
                .header(ServiceConstants.HEADER_USER_ID, userId)
                .header(ServiceConstants.HEADER_USER_ROLE, role)
                .header(ServiceConstants.HEADER_TRACE_ID, TraceContext.generate())
                .header(ServiceConstants.HEADER_GATEWAY, ServiceConstants.GATEWAY_FLAG)
                .build();
        return chain.filter(exchange.mutate().request(mutated).build());
    }

    @Override
    public int getOrder() {
        return -200;
    }

    private boolean isPublic(String path) {
        for (String p : SecurityConstants.PUBLIC_PATHS) {
            if (p.endsWith("/**")) {
                if (path.startsWith(p.substring(0, p.length() - 3))) {
                    return true;
                }
            } else if (p.equals(path)) {
                return true;
            }
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String reason) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":401,\"message\":\"" + reason + "\",\"traceId\":\""
                + TraceContext.generate() + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}
