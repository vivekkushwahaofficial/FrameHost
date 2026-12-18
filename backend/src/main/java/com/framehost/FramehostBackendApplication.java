package com.framehost;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FramehostBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(FramehostBackendApplication.class, args);
    }
}
