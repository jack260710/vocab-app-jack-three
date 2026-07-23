package com.wordbuddy.learning.controller;

import com.wordbuddy.shared.api.CommonResult;
import com.wordbuddy.shared.constant.ServiceConstants;
import com.wordbuddy.shared.util.TraceContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查接口（业务存活探针）。
 */
@RestController
@RequestMapping("/health")
public class HealthController {

    @GetMapping
    public CommonResult<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("service", ServiceConstants.SVC_LEARNING);
        data.put("status", "UP");
        data.put("traceId", TraceContext.currentTraceId());
        return CommonResult.success(data);
    }

    @GetMapping("/ping")
    public CommonResult<String> ping() {
        return CommonResult.success("pong");
    }
}
