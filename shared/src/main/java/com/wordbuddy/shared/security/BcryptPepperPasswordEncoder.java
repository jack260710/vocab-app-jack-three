package com.wordbuddy.shared.security;

import com.wordbuddy.shared.constant.SecurityConstants;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 带 pepper 的 BCrypt 密码编码器。
 * <p>
 * 做法：{@code hash = BCrypt(pepper + rawPassword)}。pepper 来自环境变量
 * {@code BCRYPT_PEPPER}，不与密码哈希一同入库，提升撞库难度。
 */
public class BcryptPepperPasswordEncoder {

    private final BCryptPasswordEncoder delegate;
    private final String pepper;

    public BcryptPepperPasswordEncoder(String pepper) {
        this(pepper, 10);
    }

    public BcryptPepperPasswordEncoder(String pepper, int strength) {
        if (pepper == null || pepper.isEmpty()) {
            throw new IllegalStateException(SecurityConstants.ENV_BCRYPT_PEPPER + " must be set");
        }
        this.pepper = pepper;
        this.delegate = new BCryptPasswordEncoder(strength);
    }

    public String encode(String rawPassword) {
        return delegate.encode(peppered(rawPassword));
    }

    public boolean matches(String rawPassword, String encoded) {
        if (encoded == null || encoded.isEmpty()) {
            return false;
        }
        return delegate.matches(peppered(rawPassword), encoded);
    }

    /** 升级密码强度判断（占位，默认 false）。 */
    public boolean upgradeEncoding(String encoded) {
        return delegate.upgradeEncoding(encoded);
    }

    private String peppered(String rawPassword) {
        return pepper + (rawPassword == null ? "" : rawPassword);
    }
}
