package com.unifiedsystem.apigateway.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.apigateway.dto.DnsRecord;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.URI;
import java.util.Map;

/**
 * Gerencia as chaves criptográficas necessárias para o Gateway
 * se comunicar com os serviços de backend (ex: calculator-service).
 * Este serviço busca as chaves do Key Distribution Service (KDS)
 * via TCP e as armazena para uso posterior.
 */
@Service
public class KeyManagementService {

    private static final Logger log = LoggerFactory.getLogger(KeyManagementService.class);

    private final DnsDiscoveryService dnsDiscovery;
    private final ObjectMapper objectMapper;

    // Chaves para se comunicar com o calculator-service
    @Getter
    private SecretKey calculatorAesKey;
    @Getter
    private SecretKey calculatorHmacKey;

    private static final String KDS_SERVICE_NAME = "key-distribution-service";
    // ID de chave compartilhado (o mesmo que o calculator-service usa)
    private static final String CALCULATOR_KEY_ID = "calculator-service";

    public KeyManagementService(DnsDiscoveryService dnsDiscovery, ObjectMapper objectMapper) {
        this.dnsDiscovery = dnsDiscovery;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void fetchKeys() {
        log.info("Buscando chaves de criptografia do KDS...");
        try {
            // Descobre o KDS via DNS
            DnsRecord kdsRecord = dnsDiscovery.discover(KDS_SERVICE_NAME);
            if (kdsRecord == null) {
                throw new IOException("Falha ao descobrir o " + KDS_SERVICE_NAME);
            }

            // O DNS retorna "host:port" ou "http://host:port"
            String kdsAddress = kdsRecord.address();
            String kdsHost;
            int kdsPort;

            // (Lógica de parse de URI/Host:Port)
            try {
                if (!kdsAddress.startsWith("http")) kdsAddress = "http://" + kdsAddress;
                URI uri = new URI(kdsAddress);
                kdsHost = uri.getHost();
                kdsPort = uri.getPort();
                if (kdsHost == null || kdsPort == -1) throw new Exception();
            } catch (Exception e) {
                String[] parts = kdsRecord.address().split(":");
                kdsHost = parts[0];
                kdsPort = Integer.parseInt(parts[1]);
            }
            
            log.info("KDS encontrado em {}:{}", kdsHost, kdsPort);

            // Conecta ao KDS e pede as chaves do calculator-service
            try (Socket socket = new Socket(kdsHost, kdsPort);
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

                // Protocolo definido no TcpServer do KDS
                String command = "GET_KEYS " + CALCULATOR_KEY_ID;
                out.println(command);

                String response = in.readLine();
                if (response == null || response.startsWith("ERROR:")) {
                    throw new IOException("KDS retornou erro: " + response);
                }

                // Resposta é um JSON: {"aesKey": "...", "hmacKey": "..."}
                Map<String, String> keys = objectMapper.readValue(response, new TypeReference<>(){});
                
                this.calculatorAesKey = CryptoUtil.aesKeyFromBase64(keys.get("aesKey"));
                this.calculatorHmacKey = CryptoUtil.hmacKeyFromBase64(keys.get("hmacKey"));

                log.info("Chaves (AES e HMAC) do 'calculator-service' obtidas com sucesso.");

            } 

        } catch (Exception e) {
            log.error("FALHA CRÍTICA AO OBTER CHAVES: A comunicação com o backend não será segura.", e);
        }
    }
}
