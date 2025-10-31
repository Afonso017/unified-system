package com.unifiedsystem.keydistribution;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class KeyDistributionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(KeyDistributionServiceApplication.class, args);
    }
}
