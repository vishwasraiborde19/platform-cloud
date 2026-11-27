package com.platform.compaction;

import org.springframework.boot.SpringApplication;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.compaction.core.JsonCompactor;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class PlatformCompactionApplication {
    public static void main(String[] args) {
        SpringApplication.run(PlatformCompactionApplication.class, args);
    }

    @Bean
    JsonCompactor jsonCompactor(ObjectMapper mapper) {
        return new JsonCompactor(mapper);
    }
}
