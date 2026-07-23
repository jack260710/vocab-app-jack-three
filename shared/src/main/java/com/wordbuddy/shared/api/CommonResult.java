package com.wordbuddy.shared.api;

import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * 统一 API 返回包装。
 *
 * @param <T> 业务数据类型
 */
@Getter
@Setter
public class CommonResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 业务状态码，成功固定为 200。 */
    private long code;
    /** 提示信息。 */
    private String message;
    /** 业务数据。 */
    private T data;
    /** 服务端追踪 ID，便于全链路排障。 */
    private String traceId;
    /** 服务端时间戳（毫秒）。 */
    private long timestamp = System.currentTimeMillis();

    public CommonResult() {
    }

    public CommonResult(long code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> CommonResult<T> success(T data) {
        return new CommonResult<>(ResultCode.SUCCESS.getCode(), ResultCode.SUCCESS.getMessage(), data);
    }

    public static <T> CommonResult<T> success(T data, String message) {
        return new CommonResult<>(ResultCode.SUCCESS.getCode(), message, data);
    }

    public static <T> CommonResult<T> success() {
        return new CommonResult<>(ResultCode.SUCCESS.getCode(), ResultCode.SUCCESS.getMessage(), null);
    }

    public static <T> CommonResult<T> failed(long code, String message) {
        return new CommonResult<>(code, message, null);
    }

    public static <T> CommonResult<T> failed(ResultCode resultCode) {
        return new CommonResult<>(resultCode.getCode(), resultCode.getMessage(), null);
    }

    public static <T> CommonResult<T> failed(ResultCode resultCode, String message) {
        return new CommonResult<>(resultCode.getCode(), message, null);
    }

    public boolean isSuccess() {
        return this.code == ResultCode.SUCCESS.getCode();
    }
}
