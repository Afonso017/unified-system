package com.unifiedsystem.servicedirectory.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Mapeia todas as configurações customizadas do application.yml
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "root")
public class Properties {

    // Configurações da porta deste serviço
    private Tcp tcp = new Tcp();

    // Configurações para encontrar o mini-dns
    private MiniDns miniDns = new MiniDns();

    // Configurações de registro deste serviço
    private Service service = new Service();

    @Data
    public static class Tcp {
        private int port;
    }

    @Data
    public static class MiniDns {
        private String host;
        private int port;
    }

    @Data
    public static class Service {
        private Registration registration = new Registration();
    }

    @Data
    public static class Registration {
        private String name;
        private String address;
        private int port;
    }
}
