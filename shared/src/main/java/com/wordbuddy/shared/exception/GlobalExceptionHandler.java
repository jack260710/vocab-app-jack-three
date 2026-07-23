package com.wordbuddy.shared.exception;

import com.wordbuddy.shared.api.CommonResult;
import com.wordbuddy.shared.api.ResultCode;
import com.wordbuddy.shared.util.TraceContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.stream.Collectors;

/**
 * 全局异常处理。统一包装为 {@link CommonResult}，并写入 traceId。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public ResponseEntity<CommonResult<Void>> handleBiz(BizException ex) {
        log.warn("BizException code={} msg={}", ex.getCode(), ex.getMessage());
        CommonResult<Void> result = CommonResult.failed(ex.getCode(), ex.getMessage());
        result.setTraceId(TraceContext.currentTraceId());
        return ResponseEntity.status(HttpStatus.OK).body(result);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<CommonResult<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return wrap(ResultCode.PARAM_INVALID, msg);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<CommonResult<Void>> handleBind(BindException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("; "));
        return wrap(ResultCode.PARAM_INVALID, msg);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<CommonResult<Void>> handleConstraint(ConstraintViolationException ex) {
        String msg = ex.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.joining("; "));
        return wrap(ResultCode.PARAM_INVALID, msg);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<CommonResult<Void>> handleMissingParam(MissingServletRequestParameterException ex) {
        return wrap(ResultCode.PARAM_INVALID, "缺少参数: " + ex.getParameterName());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<CommonResult<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return wrap(ResultCode.PARAM_INVALID, "参数类型错误: " + ex.getName());
    }

    @ExceptionHandler(NoHandlerFoundException.class)
    public ResponseEntity<CommonResult<Void>> handleNotFound(NoHandlerFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(withTrace(CommonResult.failed(ResultCode.NOT_FOUND)));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CommonResult<Void>> handleOther(Exception ex) {
        log.error("Unhandled exception", ex);
        return wrap(ResultCode.INTERNAL_ERROR, "服务器内部错误");
    }

    private ResponseEntity<CommonResult<Void>> wrap(ResultCode rc, String message) {
        CommonResult<Void> result = CommonResult.failed(rc, message);
        result.setTraceId(TraceContext.currentTraceId());
        return ResponseEntity.status(HttpStatus.OK).body(result);
    }

    private CommonResult<Void> withTrace(CommonResult<Void> result) {
        result.setTraceId(TraceContext.currentTraceId());
        return result;
    }
}
