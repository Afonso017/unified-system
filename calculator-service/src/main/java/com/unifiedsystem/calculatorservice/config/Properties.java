package com.unifiedsystem.calculatorservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "service")
public class Properties {

    // Mapeia o bloco 'calculator'
    private final Calculator calculator = new Calculator();

    // Mapeia o bloco 'service-directory'
    private final ServiceDirectory serviceDirectory = new ServiceDirectory();

    private final MiniDns miniDns = new MiniDns();

    @Data
    public static class Calculator {
        private Server server = new Server();
        private Registration registration = new Registration();
    }

    @Data
    public static class Server {
        private int port; // ex: 8090
    }

    @Data
    public static class Registration {
        private String name;    // ex: "calculator"
        private String address; // ex: "http://calculator-1:8090"
    }

    @Data
    public static class ServiceDirectory {
        private String host; // ex: "service-directory"
        private int port;    // ex: 8082
    }

    @Data
    public static class MiniDns {
        private String host;
        private int port;
    }
}
