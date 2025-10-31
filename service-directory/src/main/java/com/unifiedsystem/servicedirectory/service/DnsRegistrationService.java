package com.unifiedsystem.servicedirectory.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.client.DnsRegistrationClient; 
import com.unifiedsystem.servicedirectory.config.Properties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Serviço de registro no Mini-DNS.
 */
@Service
public class DnsRegistrationService {

    private final DnsRegistrationClient dnsClient;

    /**
     * Construtor que injeta Properties, chaves e ObjectMapper.
     */
    public DnsRegistrationService(
            Properties properties,
            ObjectMapper objectMapper, // Vem do AppConfig
            @Value("${bootstrap.security.aes-key}") String aesKey,
            @Value("${bootstrap.security.hmac-key}") String hmacKey
    ) {
        // Obter as configurações de registro (lidas do root.service.registration)
        Properties.Registration registration = properties.getService().getRegistration();
        
        // Obter as configurações do DNS (lidas do root.mini-dns)
        Properties.MiniDns dnsProps = properties.getMiniDns();

        // Formatar o endereço (ex: "service-directory:8082")
        String fullAddress = String.format("%s:%d", 
                registration.getAddress(), registration.getPort());

        // Instanciar o cliente seguro
        this.dnsClient = new DnsRegistrationClient(
                dnsProps.getHost(),
                dnsProps.getPort(),
                registration.getName(),
                fullAddress,
                aesKey,
                hmacKey,
                objectMapper
        );
    }

    @PostConstruct
    public void register() {
        if (dnsClient != null) {
            dnsClient.register();
        }
    }

    @PreDestroy
    public void remove() {
        if (dnsClient != null) {
            dnsClient.remove();
        }
    }
}
