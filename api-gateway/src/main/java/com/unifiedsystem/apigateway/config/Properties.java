package com.unifiedsystem.apigateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "root")
public class Properties {

    private final Gateway gateway = new Gateway();
    private final Services services = new Services();
    private final MiniDns miniDns = new MiniDns();

    @Data
    public static class Gateway {
        private Tcp tcp = new Tcp();
        private Registration registration = new Registration();
    }

    @Data
    public static class Tcp {
        private int port; // 8080
    }

    @Data
    public static class Registration {
        private String name;
        private String address;
        private int port;
        private String type;
    }

    @Data
    public static class Services {
        private ServiceConfig directory = new ServiceConfig();
    }

    @Data
    public static class ServiceConfig {
        private String host;
        private int port;
    }

    @Data
    public static class MiniDns {
        private String host;
        private int port;
    }
}
