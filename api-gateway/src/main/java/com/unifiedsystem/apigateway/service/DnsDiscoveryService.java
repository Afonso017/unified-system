package com.unifiedsystem.apigateway.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.apigateway.config.Properties;
import com.unifiedsystem.apigateway.dto.DnsRecord;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

/**
 * Serviço para descoberta de serviços via Mini-DNS seguro.
 * Envia comandos de descoberta (RESOLVE) criptografados e processa as respostas.
 */
@Service
public class DnsDiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(DnsDiscoveryService.class);

    private final Properties.MiniDns dnsProps;
    private final ObjectMapper objectMapper;

    // Injetar as chaves de bootstrap
    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;

    public DnsDiscoveryService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.dnsProps = properties.getMiniDns();
        this.objectMapper = objectMapper;
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }

    /**
     * Resolve um nome de serviço (ex: "service-directory") para um DnsRecord.
     *
     * @param serviceName O nome a ser resolvido.
     * @return O DnsRecord (contendo name e address) ou null se não for encontrado.
     */
    public DnsRecord discover(String serviceName) {
        // Comando em texto puro (ex: "RESOLVE service-directory")
        String command = "RESOLVE " + serviceName;
        log.info("Resolvendo via DNS (Seguro) [{}]: {}", (dnsProps.getHost() + ":" + dnsProps.getPort()), command);

        try {
            // Criptografa o comando
            String encryptedRequest = Bootstrap.encryptAndSign(
                    command, bootstrapAesKey, bootstrapHmacKey, objectMapper
            );

            // Envia o comando criptografado e recebe a resposta criptografada
            String encryptedResponse = getEncryptedResponse(encryptedRequest);

            // Descriptografa a resposta
            String response = Bootstrap.decryptAndVerify(
                    encryptedResponse, bootstrapAesKey, bootstrapHmacKey, objectMapper
            );

            // Processa a resposta descriptografada
            if (response.startsWith("ERRO:") || response.equals("NOT_FOUND")) {
                log.warn("DNS não conseguiu resolver '{}': {}", serviceName, response);
                return null;
            }

            log.info("DNS resolveu '{}' para -> {}", serviceName, response);
            return new DnsRecord(serviceName, response); // Recria o record

        } catch (Exception e) {
            log.error("Erro ao comunicar com o mini-dns seguro (Discovery)", e);
            return null;
        }
    }

    private String getEncryptedResponse(String encryptedRequest) throws IOException {
        String encryptedResponse;
        try (
            Socket socket = new Socket(dnsProps.getHost(), dnsProps.getPort());
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))
        ) {
            out.println(encryptedRequest);
            encryptedResponse = in.readLine();
        }

        if (encryptedResponse == null) {
            throw new IOException("Servidor DNS não retornou resposta.");
        }
        return encryptedResponse;
    }
}
