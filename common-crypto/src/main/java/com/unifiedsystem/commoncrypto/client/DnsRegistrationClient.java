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
 * Cliente reutilizável e seguro para registrar/remover
 * serviços no mini-dns-service.
 */
@SuppressWarnings("ClassCanBeRecord")
public class DnsRegistrationClient {

    private static final Logger log = LoggerFactory.getLogger(DnsRegistrationClient.class);

    private final String dnsHost;
    private final int dnsPort;
    private final String serviceName;
    private final String fullServiceAddress;
    
    private final SecretKey aesKey;
    private final SecretKey hmacKey;
    private final ObjectMapper objectMapper;

    /**
     * Construtor do cliente de registro DNS seguro.
     *
     * @param dnsHost               Host do mini-dns-service.
     * @param dnsPort               Porta do mini-dns-service.
     * @param serviceName           Nome do serviço a ser registrado/removido.
     * @param fullServiceAddress    Endereço completo do serviço (host:porta).
     * @param aesKeyBase64          Chave AES em Base64 para criptografia.
     * @param hmacKeyBase64         Chave HMAC em Base64 para assinatura.
     * @param objectMapper          ObjectMapper para serialização JSON.
     */
    public DnsRegistrationClient(
            String dnsHost,
            int dnsPort,
            String serviceName,
            String fullServiceAddress,
            String aesKeyBase64,
            String hmacKeyBase64,
            ObjectMapper objectMapper
    ) {
        this.dnsHost = dnsHost;
        this.dnsPort = dnsPort;
        this.serviceName = serviceName;
        this.fullServiceAddress = fullServiceAddress;
        this.aesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.hmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
        this.objectMapper = objectMapper;
    }

    public void register() {
        String command = String.format("REGISTER %s %s", serviceName, fullServiceAddress);
        log.info("Tentando registrar no mini-DNS...");
        String response = sendSecureCommand(command);
        log.info("Resposta do mini-DNS (Registro): {}", response);
    }

    public void remove() {
        String command = String.format("REMOVE %s", serviceName);
        log.info("Tentando remover registro do mini-DNS...");
        String response = sendSecureCommand(command);
        log.info("Resposta do mini-DNS (Remoção): {}", response);
    }

    /**
     * Envia um comando seguro ao mini-dns-service e retorna a resposta.
     *
     * @param command Comando a ser enviado (REGISTER ou REMOVE).
     * @return Resposta do mini-dns-service.
     */
    private String sendSecureCommand(String command) {
        try {
            String encryptedRequest = Bootstrap.encryptAndSign(
                    command, aesKey, hmacKey, objectMapper
            );
            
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

            return Bootstrap.decryptAndVerify(
                    encryptedResponse, aesKey, hmacKey, objectMapper
            );

        } catch (Exception e) {
            log.error("Erro ao comunicar com o mini-dns seguro em {}:{}", dnsHost, dnsPort, e);
            return "ERRO: " + e.getMessage();
        }
    }
}
