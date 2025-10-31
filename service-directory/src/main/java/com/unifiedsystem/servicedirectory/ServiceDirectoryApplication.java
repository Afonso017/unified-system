package com.unifiedsystem.servicedirectory;

import com.unifiedsystem.servicedirectory.config.Properties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(Properties.class)
public class ServiceDirectoryApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServiceDirectoryApplication.class, args);
    }

}
