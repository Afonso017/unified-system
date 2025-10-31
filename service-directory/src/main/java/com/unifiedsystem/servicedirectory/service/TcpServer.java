package com.unifiedsystem.servicedirectory.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import com.unifiedsystem.servicedirectory.config.Properties;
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

/**
 * Servidor TCP que lida com comandos de registro, exclusão e descoberta de serviços
 * de forma segura, utilizando criptografia AES e HMAC para garantir a confidencialidade
 * e integridade das mensagens.
 */
@Service
public class TcpServer {

    private static final Logger log = LoggerFactory.getLogger(TcpServer.class);

    private final Properties properties;
    private final Storage storageService;
    private final ObjectMapper objectMapper;

    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;

    public TcpServer(
        Properties properties,
        Storage storageService,
        ObjectMapper objectMapper,
        @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
        @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.properties = properties;
        this.storageService = storageService;
        this.objectMapper = objectMapper;
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }

    @PostConstruct
    public void startServer() {
        new Thread(this::runServer).start();
    }

    private void runServer() {
        int port = properties.getTcp().getPort();

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            log.info("Servidor de Diretório (TCP) iniciado. Escutando na porta: {}", port);
            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleEncryptedClient(clientSocket)).start();
            }
        } catch (IOException e) {
            log.error("Erro fatal no Servidor de Diretório TCP", e);
        }
    }

    private void handleEncryptedClient(Socket clientSocket) {
        try (clientSocket;
             BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
             PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true)
        ) {
            String base64Request = reader.readLine(); // Espera payload seguro
            if (base64Request == null) {
                return; // Cliente desconectou
            }

            String commandLine;
            String response;

            try {
                // Descriptografa e verifica o comando
                commandLine = Bootstrap.decryptAndVerify(
                        base64Request, bootstrapAesKey, bootstrapHmacKey, objectMapper
                );
                log.debug("Comando recebido: {}", commandLine);

                // Processa o comando
                String[] parts = commandLine.split(" ", 3);
                String command = parts[0];

                switch (command.toUpperCase()) {
                    case "REGISTER":
                        if (parts.length == 3) {
                            storageService.register(parts[1], parts[2]);
                            response = "OK";
                        } else {
                            response = "ERRO: Formato inválido. Use: REGISTER <serviceName> <address>";
                        }
                        break;

                    case "DELETE":
                        if (parts.length == 3) {
                            storageService.delete(parts[1], parts[2]);
                            response = "OK";
                        } else {
                            response = "ERRO: Formato inválido. Use: DELETE <serviceName> <address>";
                        }
                        break;

                    case "DISCOVER":
                        if (parts.length == 2) {
                            List<String> addresses = storageService.discover(parts[1]);
                            response = objectMapper.writeValueAsString(addresses); // Resposta é JSON
                        } else {
                            response = "ERRO: Formato inválido. Use: DISCOVER <serviceName>";
                        }
                        break;

                    default:
                        response = "ERRO: Comando desconhecido '" + command + "'";
                }

            } catch (Exception e) {
                log.warn("Falha ao processar requisição segura: {}", e.getMessage());
                response = "ERRO: " + e.getMessage();
            }

            // Criptografa e envia resposta
            try {
                String encryptedResponse = Bootstrap.encryptAndSign(
                        response, bootstrapAesKey, bootstrapHmacKey, objectMapper
                );
                writer.println(encryptedResponse);
            } catch (Exception e) {
                log.error("Falha CRÍTICA ao criptografar resposta do diretório.", e);
            }

        } catch (IOException e) {
            log.warn("Erro ao comunicar com o cliente (diretório seguro): {}", e.getMessage());
        }
    }
}
