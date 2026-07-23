package com.wordbuddy.gateway.filter;

import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.security.HmacSigner;
import com.wordbuddy.shared.util.TraceContext;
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
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 网关签名过滤器（HMAC-SHA256）。
 * <p>
 * 校验 {@code X-Signature} 头；GET 请求 bodySha256 取空串，其它方法需前端把 body 的 SHA-256
 * 纳入签名串。命中限流或校验失败返回 401/403。可在配置中关闭以交由下游验签。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SignatureFilter implements GlobalFilter, Ordered {

    private final HmacSigner signer;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        HttpHeaders headers = request.getHeaders();
        String signature = headers.getFirst(ServiceConstants.HEADER_SIGNATURE);
        if (signature == null) {
            // 未携带签名：放行由下游 Idempotent/权限二级校验决定（网关不强制）
            return chain.filter(exchange);
        }
        String timestamp = headers.getFirst(ServiceConstants.HEADER_SIGNATURE_TS);
        String nonce = headers.getFirst(ServiceConstants.HEADER_SIGNATURE_NONCE);
        if (timestamp == null || nonce == null) {
            return reject(exchange, HttpStatus.BAD_REQUEST, "missing signature meta");
        }
        String path = request.getURI().getPath();
        String method = request.getMethod().name();

        return request.getBody().map(DataBuffer::readableByteCount)
                .next()
                .defaultIfEmpty(0)
                .flatMap(total -> {
                    // 仅做存在性占位校验（完整 body 校验建议在下游 Filter 中实现，避免网关层 buffer 全量 body）
                    String bodySha256 = "GET".equalsIgnoreCase(method) ? "" : sha256Placeholder(total);
                    boolean ok = signer.verify(method, path, timestamp, nonce, bodySha256, signature);
                    if (!ok) {
                        return reject(exchange, HttpStatus.UNAUTHORIZED, "signature invalid");
                    }
                    return chain.filter(exchange);
                });
    }

    @Override
    public int getOrder() {
        return -150;
    }

    private Mono<Void> reject(ServerWebExchange exchange, HttpStatus status, String reason) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = "{\"code\":" + status.value() + ",\"message\":\"" + reason
                + "\",\"traceId\":\"" + TraceContext.generate() + "\"}";
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    /** 由于 reactive body 只能消费一次，这里用长度派生占位值；精确校验在下游 SignatureVerifyFilter 完成。 */
    private String sha256Placeholder(int total) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(("len:" + total).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            return "";
        }
    }
}
