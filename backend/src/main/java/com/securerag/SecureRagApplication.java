package com.securerag;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SecureRagApplication {
    public static void main(String[] args) {
        SpringApplication.run(SecureRagApplication.class, args);
    }
}
