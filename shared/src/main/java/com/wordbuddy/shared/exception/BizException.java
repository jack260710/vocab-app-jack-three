package com.wordbuddy.shared.exception;

import com.wordbuddy.shared.api.ResultCode;
import lombok.Getter;

/**
 * 业务异常。携带 {@link ResultCode} 或自定义错误码与信息。
 */
@Getter
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final long code;

    public BizException(ResultCode resultCode) {
        super(resultCode.getMessage());
        this.code = resultCode.getCode();
    }

    public BizException(ResultCode resultCode, String message) {
        super(message);
        this.code = resultCode.getCode();
    }

    public BizException(long code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(long code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public BizException(ResultCode resultCode, Throwable cause) {
        super(resultCode.getMessage(), cause);
        this.code = resultCode.getCode();
    }
}
