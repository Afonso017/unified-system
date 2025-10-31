package com.unifiedsystem.calculatorservice.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.calculatorservice.config.Properties;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import com.unifiedsystem.commoncrypto.client.DnsDiscoveryClient;
import lombok.Getter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Map;

/**
 * Serviço responsável por gerenciar as chaves criptográficas.
 * Este serviço inicia antes do registro DNS para garantir que as chaves estejam disponíveis.
 */
@Service
@Order(1) // Garante que este serviço inicie antes de se registrar no DNS
public class KeyManagementService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KeyManagementService.class);

    private final ObjectMapper objectMapper;
    private final DnsDiscoveryClient dnsDiscoveryClient;

    @Getter
    private SecretKey aesKey;
    @Getter
    private SecretKey hmacKey;

    private static final String MY_CLIENT_ID = "calculator-service";
    private static final String KDS_SERVICE_NAME = "key-distribution-service";

    public KeyManagementService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.objectMapper = objectMapper;
        Properties.MiniDns dnsProps = properties.getMiniDns();

        // Instancia o cliente de descoberta DNS
        this.dnsDiscoveryClient = new DnsDiscoveryClient(
                dnsProps.getHost(),
                dnsProps.getPort(),
                aesKeyBase64,
                hmacKeyBase64,
                objectMapper
        );
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("KeyManagementService (Ordem 1) iniciando busca de chaves...");
        try {
            // Descobre o KDS via DNS
            String kdsAddress = dnsDiscoveryClient.resolve(KDS_SERVICE_NAME);
            if (kdsAddress == null) {
                log.error("Falha ao descobrir o Key Distribution Service. Criptografia inativa.");
                return;
            }

            // Extrai host e porta
            String[] parts = kdsAddress.split(":");
            String kdsHost = parts[0];
            int kdsPort = Integer.parseInt(parts[1]);

            // Conecta ao KDS
            log.info("Conectando ao KDS em {}:{} para buscar chaves...", kdsHost, kdsPort);
            try (Socket socket = new Socket(kdsHost, kdsPort);
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

                String command = "GET_KEYS " + MY_CLIENT_ID;
                out.println(command);

                String response = in.readLine();
                if (response == null || response.startsWith("ERROR:")) {
                    throw new IOException("KDS retornou erro: " + response);
                }

                Map<String, String> keys = objectMapper.readValue(response, new TypeReference<>(){});

                // Armazena as chaves nos campos da classe
                this.aesKey = CryptoUtil.aesKeyFromBase64(keys.get("aesKey"));
                this.hmacKey = CryptoUtil.hmacKeyFromBase64(keys.get("hmacKey"));

                log.info("Chaves AES e HMAC recebidas e armazenadas com sucesso.");

            } catch (Exception e) {
                log.error("Falha ao buscar chaves do KDS", e);
            }

        } catch (Exception e) {
            log.error("Erro no processo de inicialização de chaves", e);
        }
    }
}
