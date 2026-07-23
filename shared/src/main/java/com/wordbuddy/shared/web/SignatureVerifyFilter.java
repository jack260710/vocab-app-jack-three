package com.wordbuddy.shared.web;

import com.wordbuddy.shared.api.CommonResult;
import com.wordbuddy.shared.api.ResultCode;
import com.wordbuddy.shared.constant.SecurityConstants;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.security.HmacSigner;
import com.wordbuddy.shared.util.JsonUtils;
import com.wordbuddy.shared.util.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.util.StreamUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 请求签名校验过滤器（HMAC-SHA256）。
 * <p>
 * 对非网关入口或要求强一致性的写接口校验 {@code X-Signature} 头。
 * 命中 {@link SecurityConstants#PUBLIC_PATHS} 的路径跳过校验；经网关且带
 * {@code X-Gateway=true} 的请求默认放行（网关已统一验签）。
 * <p>
 * 通过 {@link ContentCachingRequestWrapper} 读取 body 计算 SHA-256，不影响后续消费。
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SignatureVerifyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(SignatureVerifyFilter.class);

    private final HmacSigner signer;
    private final boolean verifyGatewayRequests;

    public SignatureVerifyFilter(HmacSigner signer) {
        this(signer, false);
    }

    public SignatureVerifyFilter(HmacSigner signer, boolean verifyGatewayRequests) {
        this.signer = signer;
        this.verifyGatewayRequests = verifyGatewayRequests;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isPublic(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        // 经网关且不强制校验 → 放行
        if (!verifyGatewayRequests && ServiceConstants.GATEWAY_FLAG.equals(request.getHeader(ServiceConstants.HEADER_GATEWAY))) {
            filterChain.doFilter(request, response);
            return;
        }

        ContentCachingRequestWrapper wrapped = request instanceof ContentCachingRequestWrapper
                ? (ContentCachingRequestWrapper) request
                : new ContentCachingRequestWrapper(request);

        String signature = wrapped.getHeader(ServiceConstants.HEADER_SIGNATURE);
        String timestamp = wrapped.getHeader(ServiceConstants.HEADER_SIGNATURE_TS);
        String nonce = wrapped.getHeader(ServiceConstants.HEADER_SIGNATURE_NONCE);

        if (signature == null || timestamp == null || nonce == null) {
            reject(response, ResultCode.SIGN_INVALID, "missing signature headers");
            return;
        }

        // body 可能尚未被读取，强制触发读取
        wrapped.getParameterMap();
        byte[] bodyBytes = StreamUtils.copyToByteArray(wrapped.getInputStream());
        String bodySha256 = sha256Hex(bodyBytes);

        String method = wrapped.getMethod();
        boolean ok = signer.verify(method, path, timestamp, nonce, bodySha256, signature);
        if (!ok) {
            log.warn("[signature] verify failed method={} path={} traceId={}", method, path,
                    TraceContext.currentTraceId());
            reject(response, ResultCode.SIGN_INVALID, "signature verification failed");
            return;
        }

        // 由于 body 已被 InputStream 读取，需用 wrapped 传递给后续；这里用 wrapper 继续链
        filterChain.doFilter(wrapped, response);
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

    private void reject(HttpServletResponse response, ResultCode rc, String msg) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        CommonResult<Void> result = CommonResult.failed(rc, msg);
        result.setTraceId(TraceContext.currentTraceId());
        response.getWriter().write(JsonUtils.toJson(result));
    }

    private static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(data == null ? new byte[0] : data);
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            return "";
        }
    }
}
