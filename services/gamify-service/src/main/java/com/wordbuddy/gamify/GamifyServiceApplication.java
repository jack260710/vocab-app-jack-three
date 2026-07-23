package com.wordbuddy.gamify;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

/**
 * gamify-service 启动类。
 */
@SpringBootApplication
@EnableDiscoveryClient
@MapperScan("com.wordbuddy.gamify.mapper")
public class GamifyServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(GamifyServiceApplication.class, args);
    }
}
