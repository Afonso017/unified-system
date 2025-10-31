package com.unifiedsystem.keydistribution.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.client.DnsRegistrationClient;
import com.unifiedsystem.keydistribution.config.Properties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

@Service
@Order(2) // Garante que este serviço seja iniciado após outros serviços necessários
public class DnsRegistrationService implements ApplicationRunner {

    private final DnsRegistrationClient dnsClient;

    public DnsRegistrationService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKey,
            @Value("${bootstrap.security.hmac-key}") String hmacKey
    ) {
        Properties.Registration registration = properties.getService().getRegistration();
        Properties.MiniDns dnsProps = properties.getMiniDns();

        // Remove o prefixo "http://" do endereço antes de passar para o cliente DNS
        String fullAddress = registration.getAddress().replace("http://", "");

        this.dnsClient = new DnsRegistrationClient(
                dnsProps.getHost(),
                dnsProps.getPort(),
                registration.getName(),
                fullAddress, // Passa o endereço completo
                aesKey,
                hmacKey,
                objectMapper
        );
    }

    @Override
    public void run(ApplicationArguments args) {
        if (dnsClient != null) {
            dnsClient.register();
        }

        // Adiciona um shutdown hook para remover o registro
        Runtime.getRuntime().addShutdownHook(new Thread(this::remove));
    }

    public void remove() {
        if (dnsClient != null) {
            dnsClient.remove();
        }
    }
}
