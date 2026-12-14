package com.smartbiz.core;

import com.smartbiz.core.analytics.ai.AiServiceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AiServiceProperties.class)
public class SmartBizApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartBizApplication.class, args);
    }
}
