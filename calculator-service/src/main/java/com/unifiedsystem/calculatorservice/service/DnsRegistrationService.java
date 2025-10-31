package com.unifiedsystem.calculatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.calculatorservice.config.Properties;
import com.unifiedsystem.commoncrypto.client.DnsRegistrationClient;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Serviço responsável por registrar e remover o serviço de calculadora
 * no MiniDNS ao iniciar e parar a aplicação.
 */
@Service
public class DnsRegistrationService {

    private final DnsRegistrationClient dnsClient;

    public DnsRegistrationService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKey,
            @Value("${bootstrap.security.hmac-key}") String hmacKey
    ) {
        // Lê as propriedades necessárias
        Properties.Registration registrationProps = properties.getCalculator().getRegistration();
        Properties.MiniDns dnsProps = properties.getMiniDns();

        // O <name> é o nome único (ex: "calculator-1")
        String serviceName = registrationProps.getName();

        // O <address> é o endereço sem protocolo (ex: "calculator-1:8090")
        String fullAddress = registrationProps.getAddress().replace("http://", "");

        // Inicializa o cliente de registro DNS seguro
        this.dnsClient = new DnsRegistrationClient(
                dnsProps.getHost(),
                dnsProps.getPort(),
                serviceName,
                fullAddress,
                aesKey,
                hmacKey,
                objectMapper
        );
    }

    @PostConstruct
    public void register() {
        dnsClient.register();
    }

    @PreDestroy
    public void remove() {
        dnsClient.remove();
    }
}
