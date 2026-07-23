package com.wordbuddy.learning;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * 学习服务启动类。学习记录写接口应标注 {@code @Idempotent} 防重复。
 */
@SpringBootApplication
@EnableDiscoveryClient
@MapperScan("com.wordbuddy.learning.mapper")
public class LearningServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(LearningServiceApplication.class, args);
    }
}
