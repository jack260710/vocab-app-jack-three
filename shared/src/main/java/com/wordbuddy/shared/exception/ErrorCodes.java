package com.wordbuddy.shared.exception;

import com.wordbuddy.shared.api.ResultCode;

/**
 * 错误码聚合入口，便于按模块查找错误码。具体取值见 {@link com.wordbuddy.shared.api.ErrorCodeConstants}。
 */
public final class ErrorCodes {

    private ErrorCodes() {
    }

    /** 未知错误，兜底使用。 */
    public static final ResultCode UNKNOWN = ResultCode.INTERNAL_ERROR;

    /** 下游熔断/限流时返回。 */
    public static final ResultCode DOWNSTREAM_BLOCKED = ResultCode.SERVICE_UNAVAILABLE;

    /** 幂等拦截重复写请求。 */
    public static final ResultCode IDEMPOTENT = ResultCode.IDEMPOTENT_REJECT;

    public static ResultCode fromCode(long code) {
        for (ResultCode rc : ResultCode.values()) {
            if (rc.getCode() == code) {
                return rc;
            }
        }
        return UNKNOWN;
    }
}
