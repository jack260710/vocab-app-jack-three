package com.wordbuddy.shared.security;

import com.wordbuddy.shared.constant.SecurityConstants;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * HMAC-SHA256 请求签名/验签工具。
 * <p>
 * 签名串：{@code METHOD\nPATH\ntimestamp\nnonce\nbodySha256}；
 * 签名值：{@code Base64(HmacSHA256(secret, signString))}，置于 {@code X-Signature} 头。
 * 验签时校验时间戳偏移不超过 {@link SecurityConstants#SIGN_MAX_SKEW_SECONDS} 秒以防重放。
 */
public final class HmacSigner {

    private final byte[] secretBytes;

    public HmacSigner(String hmacSecret) {
        if (hmacSecret == null || hmacSecret.isEmpty()) {
            throw new IllegalStateException(SecurityConstants.ENV_HMAC_SECRET + " must be set");
        }
        this.secretBytes = hmacSecret.getBytes(StandardCharsets.UTF_8);
    }

    /** 计算签名。bodySha256 可为空字符串。 */
    public String sign(String method, String path, String timestamp, String nonce, String bodySha256) {
        String signStr = buildSignString(method, path, timestamp, nonce, bodySha256);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            byte[] raw = mac.doFinal(signStr.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC sign failed", e);
        }
    }

    /** 常量时间比较验签。 */
    public boolean verify(String method, String path, String timestamp, String nonce,
                          String bodySha256, String signature) {
        if (signature == null) {
            return false;
        }
        // 时间戳防重放
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        long skew = Math.abs(System.currentTimeMillis() / 1000L - ts);
        if (skew > SecurityConstants.SIGN_MAX_SKEW_SECONDS) {
            return false;
        }
        String expected = sign(method, path, timestamp, nonce, bodySha256);
        return constantTimeEquals(expected, signature);
    }

    private static String buildSignString(String method, String path, String timestamp,
                                          String nonce, String bodySha256) {
        return method + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + bodySha256;
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        byte[] ab = a.getBytes(StandardCharsets.UTF_8);
        byte[] bb = b.getBytes(StandardCharsets.UTF_8);
        if (ab.length != bb.length) {
            return false;
        }
        int r = 0;
        for (int i = 0; i < ab.length; i++) {
            r |= ab[i] ^ bb[i];
        }
        return r == 0;
    }
}
