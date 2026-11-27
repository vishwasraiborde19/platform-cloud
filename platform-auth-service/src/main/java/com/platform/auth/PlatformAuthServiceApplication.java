package com.platform.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@org.springframework.scheduling.annotation.EnableScheduling
public class PlatformAuthServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(PlatformAuthServiceApplication.class, args);
    }
}
