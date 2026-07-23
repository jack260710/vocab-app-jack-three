package com.wordbuddy.gateway.filter;

import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.util.TraceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * 请求日志过滤器：记录 method/path/状态码/耗时/traceId，生成网关层 traceId 并透传。
 */
@Slf4j
@Component
public class RequestLogFilter implements GlobalFilter, Ordered {

    private static final String START_TIME_ATTR = "wordbuddy.startTime";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String traceId = exchange.getRequest().getHeaders().getFirst(ServiceConstants.HEADER_TRACE_ID);
        if (traceId == null || traceId.isEmpty()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        final String finalTraceId = traceId;
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .header(ServiceConstants.HEADER_TRACE_ID, finalTraceId)
                .header(ServiceConstants.HEADER_REQUEST_ID, UUID.randomUUID().toString().replace("-", ""))
                .build();
        ServerWebExchange ex = exchange.mutate().request(mutated).build();
        ex.getAttributes().put(START_TIME_ATTR, System.currentTimeMillis());

        return chain.filter(ex).doFinally(signal -> {
            long start = (long) ex.getAttributes().getOrDefault(START_TIME_ATTR, System.currentTimeMillis());
            long cost = System.currentTimeMillis() - start;
            ServerHttpRequest req = ex.getRequest();
            ServerHttpResponse resp = ex.getResponse();
            Integer status = resp.getStatusCode() == null ? 0 : resp.getStatusCode().value();
            log.info("[gateway] traceId={} method={} path={} status={} cost={}ms",
                    finalTraceId, req.getMethod().name(), req.getURI().getPath(), status, cost);
        });
    }

    @Override
    public int getOrder() {
        return -300;
    }
}
