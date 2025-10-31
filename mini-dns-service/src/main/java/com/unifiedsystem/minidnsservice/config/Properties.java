package com.unifiedsystem.minidnsservice.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Propriedades de configuração para o mini-dns.
 * <p>
 * Define as portas TCP para push (clientes requisitantes) e register (clientes registradores).
 */
@Setter
@Getter
@Configuration
@ConfigurationProperties(prefix = "dns.tcp")
public class Properties {
    private int pushPort;
    private int registerPort;
}
