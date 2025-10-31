package com.unifiedsystem.commoncrypto.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

/**
 * Cliente reutilizável e seguro para descobrir
 * serviços no mini-dns-service.
 */
public class DnsDiscoveryClient {

    private static final Logger log = LoggerFactory.getLogger(DnsDiscoveryClient.class);

    private final String dnsHost;
    private final int dnsPort;
    private final SecretKey aesKey;
    private final SecretKey hmacKey;
    private final ObjectMapper objectMapper;

    public DnsDiscoveryClient(
            String dnsHost,
            int dnsPort,
            String aesKeyBase64,
            String hmacKeyBase64,
            ObjectMapper objectMapper
    ) {
        this.dnsHost = dnsHost;
        this.dnsPort = dnsPort;
        this.aesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.hmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
        this.objectMapper = objectMapper;
    }

    /**
     * Resolve um nome de serviço (ex: "service-directory")
     * e retorna o endereço (ex: "service-directory:8082").
     */
    public String resolve(String serviceName) {
        String command = "RESOLVE " + serviceName;
        log.info("Resolvendo via DNS (Seguro) [{}]: {}", (dnsHost + ":" + dnsPort), command);

        try {
            String encryptedResponse = getEncryptedResponse(command);

            // Descriptografa a resposta
            String response = Bootstrap.decryptAndVerify(
                    encryptedResponse, aesKey, hmacKey, objectMapper
            );

            // Processar a resposta descriptografada
            if (response.startsWith("ERRO:") || response.equals("NOT_FOUND")) {
                log.warn("DNS não conseguiu resolver '{}': {}", serviceName, response);
                return null;
            }

            // A resposta é o endereço (String)
            log.info("DNS resolveu '{}' para -> {}", serviceName, response);
            return response;

        } catch (Exception e) {
            log.error("Erro ao comunicar com o mini-dns (Discovery)", e);
            return null; // Retorna null em caso de falha na criptografia ou conexão
        }
    }

    private String getEncryptedResponse(String command) throws Exception {
        // Criptografa o comando
        String encryptedRequest = Bootstrap.encryptAndSign(
                command, aesKey, hmacKey, objectMapper
        );

        // Envia mensagem criptografada ao mini-dns e aguarda resposta criptografada
        String encryptedResponse;
        try (
            Socket socket = new Socket(dnsHost, dnsPort);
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
