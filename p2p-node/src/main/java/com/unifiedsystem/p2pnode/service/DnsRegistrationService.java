package com.unifiedsystem.p2pnode.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.client.DnsRegistrationClient;
import com.unifiedsystem.p2pnode.config.Properties;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Service
@Order(1) // Garante que o registro ocorra antes do TcpServer iniciar
public class DnsRegistrationService {

    private final DnsRegistrationClient dnsClient;

    public DnsRegistrationService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKey,
            @Value("${bootstrap.security.hmac-key}") String hmacKey
    ) {
        Properties.Node nodeProps = properties.getNode();
        Properties.MiniDns dnsProps = properties.getMiniDns();
        
        // Endereço (ex: "p0:9000")
        String fullAddress = String.format("%s:%d", 
                nodeProps.getId(), // Usa o ID (p0) como host, pois está na rede Docker
                nodeProps.getPort());

        this.dnsClient = new DnsRegistrationClient(
                dnsProps.getHost(),
                dnsProps.getPort(),
                nodeProps.getId(), // Nome do registro (ex: "p0")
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
