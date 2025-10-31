package com.unifiedsystem.minidnsservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import com.unifiedsystem.minidnsservice.config.Properties;
import com.unifiedsystem.minidnsservice.dto.DnsRecord;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Serviço TCP para transmitir atualizações de DNS em tempo real para clientes conectados.
 * As mensagens são criptografadas usando chaves de bootstrap.
 */
@Service
public class TcpPushService {

    private static final Logger log = LoggerFactory.getLogger(TcpPushService.class);

    private final Properties properties;
    private final ObjectMapper objectMapper;
    private final List<PrintWriter> pushClients = new CopyOnWriteArrayList<>();

    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;

    public TcpPushService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        // Carregar as chaves
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }

    @PostConstruct
    public void startServer() {
        new Thread(this::runPushServer).start();
    }

    private void runPushServer() {
        int port = properties.getPushPort();

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            log.info("Servidor Push (Seguro) iniciado. Escutando na porta: {}", port);
            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handlePushClient(clientSocket)).start();
            }
        } catch (IOException e) {
            log.error("Erro fatal no Servidor Push", e);
        }
    }

    /**
     * Lida com um cliente que se conecta para ouvir as atualizações.
     */
    private void handlePushClient(Socket clientSocket) {
        log.info("Novo cliente ouvinte conectado: {}", clientSocket.getRemoteSocketAddress());
        try (
            PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true);
            BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()))
        ) {
            pushClients.add(writer);
            log.info("Total de ouvintes: {}", pushClients.size());

            // Mantém a conexão aberta, lendo
            while (reader.readLine() != null) {
                // O cliente não deve enviar nada, apenas manter a conexão viva
            }

        } catch (IOException e) {
            log.warn("Ouvinte desconectado: {}", e.getMessage());
        } finally {
            log.info("Ouvinte removido. Total: {}", pushClients.size());
        }
    }

    /**
     * Transmite a atualização para todos os ouvintes.
     */
    public void broadcastUpdate(DnsRecord record) {
        if (pushClients.isEmpty()) {
            return;
        }

        try {
            // Serializa o DnsRecord para JSON (texto puro)
            String jsonRecord = objectMapper.writeValueAsString(record);

            // Criptografa o JSON usando as chaves de bootstrap
            String encryptedPayload = Bootstrap.encryptAndSign(
                    jsonRecord,
                    bootstrapAesKey,
                    bootstrapHmacKey,
                    objectMapper
            );

            log.info("Transmitindo atualização para {} clientes: {}", pushClients.size(), jsonRecord);

            // Envia o payload criptografado
            for (PrintWriter writer : pushClients) {
                writer.println(encryptedPayload);
            }

        } catch (Exception e) {
            log.error("Falha ao transmitir atualização de push segura", e);
        }
    }
}
