package com.unifiedsystem.keydistribution.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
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
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Servidor TCP simples para distribuição de chaves e operações de criptografia.
 * Clientes podem se conectar e enviar comandos para obter chaves, criptografar e descriptografar dados.
 */
@Service
@Order(1) // Garante que o servidor TCP inicie antes de se registrar no DNS
public class TcpServer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TcpServer.class);

    @Value("${server.port}")
    private int port;

    private final KeyStorageService keyStorage;
    private final ObjectMapper objectMapper;

    public TcpServer(KeyStorageService keyStorage, ObjectMapper objectMapper) {
        this.keyStorage = keyStorage;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Iniciando Thread do Servidor TCP na porta {}", port);
        new Thread(this::startServer).start();
    }

    private void startServer() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            log.info("Servidor KeyDistributionService escutando na porta {}", port);

            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    log.debug("Novo cliente conectado: {}", clientSocket.getInetAddress());
                    new Thread(() -> handleClient(clientSocket)).start();
                } catch (IOException e) {
                    log.error("Erro ao aceitar conexão de cliente", e);
                }
            }
        } catch (IOException e) {
            log.error("Falha ao iniciar o ServerSocket na porta {}", port, e);
        }
    }

    private void handleClient(Socket socket) {
        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            String requestLine = in.readLine();
            if (requestLine == null) return;
            String response = processCommand(requestLine);
            out.println(response);
        } catch (Exception e) {
            log.error("Erro ao processar cliente: {}", e.getMessage(), e);
            try (PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
                out.println("ERRO: " + e.getMessage());
            } catch (IOException ioException) { /* Ignora */ }
        } finally {
            try {
                socket.close();
            } catch (IOException e) { /* Ignora */ }
        }
    }

    /**
     * Define o protocolo TCP simples. <br>
     * Comandos esperados (separados por espaço): <br>
     * 1. GET_KEYS <clientId> (Inseguro, retorna JSON) <br>
     * 2. ENCRYPT <clientId> <plainTextBase64> (Retorna Base64(JSON(Payload))) <br>
     * 3. DECRYPT <clientId> <base64JsonPayload> (Retorna PlainTextBase64)
     */
    private String processCommand(String commandLine) throws Exception {
        String[] parts = commandLine.split(" ", 3);
        String command = parts[0].toUpperCase();

        if (parts.length < 2) {
            return "ERRO: Comando incompleto. Formato: CMD <clientId> [data]";
        }
        String clientId = parts[1];

        switch (command) {
            case "GET_KEYS":
                // Retorna JSON com as chaves em Base64
                return getKeys(clientId);

            case "ENCRYPT":
                if (parts.length < 3)
                    return "ERRO: Comando ENCRYPT incompleto, use ENCRYPT <clientId> <plainTextBase64>.";

                // O payload é o texto puro em base64
                String plainText = new String(CryptoUtil.fromBase64(parts[2]), StandardCharsets.UTF_8);

                // Retorna Base64(JSON(Payload))
                return encryptData(clientId, plainText);

            case "DECRYPT":
                if (parts.length < 3)
                    return "ERRO: Comando DECRYPT incompleto, use DECRYPT <clientId> <base64JsonPayload>.";

                // O payload é o Base64(JSON(Payload))
                String base64JsonPayload = parts[2];

                // Retorna o texto puro em Base64
                return decryptData(clientId, base64JsonPayload);

            default:
                return "ERRO: Comando desconhecido '" + command + "'";
        }
    }

    /**
     * Retorna as chaves AES e HMAC em Base64 num JSON.
     */
    private String getKeys(String clientId) throws Exception {
        if (keyStorage.getAesKey(clientId).isEmpty()) {
            keyStorage.generateAndStoreKeys(clientId);
        }
        SecretKey aesKey = keyStorage.getAesKey(clientId).orElseThrow();
        SecretKey hmacKey = keyStorage.getHmacKey(clientId).orElseThrow();

        Map<String, String> keys = Map.of(
                "aesKey", CryptoUtil.toBase64(aesKey),
                "hmacKey", CryptoUtil.toBase64(hmacKey)
        );
        return objectMapper.writeValueAsString(keys);
    }

    /**
     * Criptografa e assina o texto puro fornecido.
     *
     * @param clientId  ID do cliente para obter as chaves
     * @param plainText Texto puro a ser encriptado
     * @return Payload encriptado e assinado em Base64(JSON)
     */
    private String encryptData(String clientId, String plainText) throws Exception {
        SecretKey aesKey = keyStorage.getAesKey(clientId)
                .orElseThrow(() -> new RuntimeException("Chave AES não encontrada"));

        SecretKey hmacKey = keyStorage.getHmacKey(clientId)
                .orElseThrow(() -> new RuntimeException("Chave HMAC não encontrada"));

        return Bootstrap.encryptAndSign(plainText, aesKey, hmacKey, objectMapper);
    }

    /**
     * Descriptografa e verifica o payload fornecido.
     *
     * @param clientId          ID do cliente para obter as chaves
     * @param base64JsonPayload Payload encriptado e assinado em Base64(JSON)
     * @return Texto puro em Base64
     */
    private String decryptData(String clientId, String base64JsonPayload) throws Exception {
        SecretKey aesKey = keyStorage.getAesKey(clientId)
                .orElseThrow(() -> new RuntimeException("Chave AES não encontrada"));
        SecretKey hmacKey = keyStorage.getHmacKey(clientId)
                .orElseThrow(() -> new RuntimeException("Chave HMAC não encontrada"));

        String plainText = Bootstrap.decryptAndVerify(base64JsonPayload, aesKey, hmacKey, objectMapper);

        return CryptoUtil.toBase64(plainText.getBytes(StandardCharsets.UTF_8));
    }
}
