package com.quizmaster.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class QuizmasterAiServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(QuizmasterAiServiceApplication.class, args);
    }
}
