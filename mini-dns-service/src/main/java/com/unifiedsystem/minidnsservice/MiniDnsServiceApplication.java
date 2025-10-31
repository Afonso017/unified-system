package com.unifiedsystem.minidnsservice;

import com.unifiedsystem.minidnsservice.config.Properties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(Properties.class)
public class MiniDnsServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniDnsServiceApplication.class, args);
    }

}
