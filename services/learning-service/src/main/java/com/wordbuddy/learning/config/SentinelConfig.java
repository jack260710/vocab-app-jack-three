package com.wordbuddy.learning.config;

import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.init.InitFunc;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.fasterxml.jackson.core.type.TypeReference;
import com.wordbuddy.shared.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Sentinel 配置：从 Nacos 拉取流控/熔断规则。
 */
@Slf4j
@Configuration
public class SentinelConfig implements InitFunc {

    @Value("${spring.cloud.sentinel.transport.dashboard:sentinel:8858}")
    private String dashboard;
    @Value("${wordbuddy.sentinel.nacos.server-addr:${NACOS_SERVER_ADDR:nacos:8848}}")
    private String nacosAddr;
    @Value("${wordbuddy.sentinel.nacos.namespace:${NACOS_NAMESPACE:prod}}")
    private String namespace;
    @Value("${wordbuddy.sentinel.nacos.group:${NACOS_GROUP:WORDBUDDY_GROUP}}")
    private String group;
    @Value("${wordbuddy.sentinel.nacos.flow-data-id:learning-service-flow.json}")
    private String flowDataId;
    @Value("${wordbuddy.sentinel.nacos.degrade-data-id:learning-service-degrade.json}")
    private String degradeDataId;

    @Bean
    public ReadableDataSource<String, List<FlowRule>> flowRuleDataSource() {
        NacosDataSource<List<FlowRule>> ds = new NacosDataSource<>(
                nacosAddr, namespace, group, flowDataId,
                source -> parseList(source, new TypeReference<List<FlowRule>>() {
                }));
        FlowRuleManager.register2Property(ds.getSource());
        return ds;
    }

    @Bean
    public ReadableDataSource<String, List<DegradeRule>> degradeRuleDataSource() {
        NacosDataSource<List<DegradeRule>> ds = new NacosDataSource<>(
                nacosAddr, namespace, group, degradeDataId,
                source -> parseList(source, new TypeReference<List<DegradeRule>>() {
                }));
        DegradeRuleManager.register2Property(ds.getSource());
        return ds;
    }

    private static <T> T parseList(String source, TypeReference<T> type) {
        try {
            return JsonUtils.mapper().readValue(source, type);
        } catch (Exception e) {
            log.error("[sentinel] parse rules failed source={}", source, e);
            return null;
        }
    }

    @Override
    public void init() {
        log.info("[sentinel] init dashboard={}", dashboard);
    }
}
