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
import java.net.SocketException;
import java.util.regex.Pattern;

/**
 * Serviço TCP para registro e resolução de nomes DNS. <br>
 * Aceita conexões de clientes que desejam registrar ou resolver nomes DNS.
 */
@Service
public class TcpRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(TcpRegistrationService.class);

    private final Properties properties;
    private final DnsStorageService storageService;
    private final TcpPushService pushService;
    private final ObjectMapper objectMapper;

    // Define um padrão simples para um endereço válido
    // Permite: alfanuméricos, : (dois pontos), . (ponto), - (hífen), e / (barra)
    // Valida: "192.168.1.1", "http://my-host:8080", "service-name"
    private static final Pattern ADDRESS_PATTERN = Pattern.compile("^[a-zA-Z0-9.:/-]+$");

    // Chaves de segurança injetadas
    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;

    public TcpRegistrationService(
            Properties properties,
            DnsStorageService storageService,
            TcpPushService pushService,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.properties = properties;
        this.storageService = storageService;
        this.pushService = pushService;
        this.objectMapper = objectMapper;
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }

    @PostConstruct
    public void startServer() {
        // Inicializa o servidor de registro em uma nova thread
        new Thread(this::runRegistrationServer).start();
    }

    private void runRegistrationServer() {
        // Porta de registro
        int port = properties.getRegisterPort();

        try (ServerSocket serverSocket = new ServerSocket(port)) {
            log.info("Servidor TCP (Registro) iniciado. Escutando na porta: {}", port);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleEncryptedClientRequest(clientSocket)).start();
            }
        } catch (IOException e) {
            log.error("Erro fatal no Servidor TCP (Registro)", e);
        }
    }

    /**
     * Lida com um cliente conectado na porta de comando (8081). <br>
     * Aceita os comandos: <br>
     * - RESOLVE name <br>
     * - REGISTER name address <br>
     * - LIST <br>
     * - REMOVE name <br>
     */
    private void handleEncryptedClientRequest(Socket clientSocket) {
        log.info("Novo cliente registrador conectado: {}", clientSocket.getRemoteSocketAddress());

        try (
            BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true)
        ) {
            String base64Request;
            while ((base64Request = reader.readLine()) != null) {
                String commandLine;
                String response;

                try {
                    // Descriptografa e verifica a requisição recebida
                    commandLine = Bootstrap.decryptAndVerify(
                            base64Request, bootstrapAesKey, bootstrapHmacKey, objectMapper
                    );
                    log.debug("Requisição segura recebida e descriptografada: {}", commandLine);

                    // Parsing do comando
                    String[] parts = commandLine.split(" ");
                    String command = parts[0].toUpperCase();

                    switch (command) {
                        case "REGISTER" -> {
                            if (parts.length == 3) {
                                String name = parts[1];
                                String address = parts[2];

                                if (!ADDRESS_PATTERN.matcher(address).matches()) {
                                    log.warn("Comando REGISTER com endereço inválido: {}", commandLine);
                                    response = "ERRO: Endereço inválido. Contém caracteres não permitidos.";
                                    break;
                                }

                                DnsRecord record = new DnsRecord(name, address);
                                storageService.register(record);
                                pushService.broadcastUpdate(record);

                                log.info("Registro bem-sucedido: {} -> {}", name, address);
                                response = "Registro bem-sucedido: " + name + " -> " + address;
                            } else {
                                log.warn("Comando REGISTER mal formatado: {}", commandLine);
                                response = "ERRO: Formato inválido. Use: REGISTER <name> <address>";
                            }
                        }

                        case "RESOLVE" -> {
                            if (parts.length == 2) {
                                String name = parts[1];
                                String address = storageService.resolve(name);

                                if (address != null) {
                                    log.info("Resolução bem-sucedida: {} -> {}", name, address);
                                    response = address; // A resposta é o próprio endereço
                                } else {
                                    log.info("Resolução falhou: {} não encontrado.", name);
                                    response = "NOT_FOUND";
                                }
                            } else {
                                log.warn("Comando RESOLVE mal formatado: {}", commandLine);
                                response = "ERRO: Formato inválido, use: RESOLVE <name>";
                            }
                        }

                        case "LIST" -> {
                            if (parts.length == 1) {
                                StringBuilder sb = new StringBuilder();
                                for (DnsRecord record : storageService.listAll()) {
                                    sb.append(record.name()).append(" -> ").append(record.address()).append("\n");
                                }
                                response = sb.toString().trim();
                                log.info("Lista de registros solicitada.");
                            } else {
                                log.warn("Comando LIST mal formatado: {}", commandLine);
                                response = "ERRO: Formato inválido, use: LIST";
                            }
                        }

                        case "REMOVE" -> {
                            if (parts.length == 2) {
                                String name = parts[1];
                                DnsRecord record = new DnsRecord(name, null);
                                storageService.remove(record.name());
                                pushService.broadcastUpdate(record);

                                log.info("Remoção de registro solicitada: {}", name);
                                response = "Remoção solicitada para: " + name;
                            } else {
                                log.warn("Comando REMOVE mal formatado: {}", commandLine);
                                response = "ERRO: Formato inválido. Use: REMOVE <name>";
                            }
                        }

                        default -> {
                            log.warn("Comando desconhecido recebido: {}", commandLine);
                            response = "Comando desconhecido, use: RESOLVE <name> ou REGISTER <name> <address>";
                        }
                    }

                } catch (Exception e) {
                    // Captura falhas de segurança (HMAC, CRC32) ou de descriptografia
                    log.warn("Falha ao processar requisição segura: {}", e.getMessage());
                    response = "ERRO: " + e.getMessage();
                }

                // Criptografa e envia a resposta
                try {
                    String encryptedResponse = Bootstrap.encryptAndSign(
                            response, bootstrapAesKey, bootstrapHmacKey, objectMapper
                    );
                    writer.println(encryptedResponse);
                } catch (Exception e) {
                    log.error("Falha CRÍTICA ao criptografar resposta.", e);
                    // Se não puder criptografar, não há o que fazer
                }
            }

            log.info("Cliente desconectado: {}", clientSocket.getRemoteSocketAddress());

        } catch (SocketException e) {
            log.warn("Conexão com o cliente perdida: {}", e.getMessage());
        } catch (IOException e) {
            log.warn("Erro ao comunicar com o cliente registrador: {}", e.getMessage());
        } finally {
            try {
                // Garante que o socket do cliente seja fechado
                if (!clientSocket.isClosed()) clientSocket.close();
            } catch (IOException e) {
                log.warn("Erro ao fechar o socket do cliente: {}", e.getMessage());
            }
        }
    }
}
