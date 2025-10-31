package com.unifiedsystem.calculatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.calculatorservice.config.Properties;
import com.unifiedsystem.commoncrypto.Bootstrap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

/**
 * Servidor principal do calculator-service.
 * Processa conexões TCP do gateway, recebe comandos de cálculo,
 * e responde com os resultados.
 */
@Service
@Order(2) // Garante que este serviço inicie após o KeyManagementService
public class TcpServer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TcpServer.class);

    private final Properties.Server serverProps;
    private final CalculationService calculationService;

    private final KeyManagementService keyManagementService;
    private final ObjectMapper objectMapper;

    public TcpServer(
            Properties properties,
            CalculationService calculationService,
            KeyManagementService keyManagementService,
            ObjectMapper objectMapper
    ) {
        this.serverProps = properties.getCalculator().getServer();
        this.calculationService = calculationService;
        this.keyManagementService = keyManagementService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("TcpServer iniciando thread de escuta...");
        new Thread(() -> {
            try (ServerSocket serverSocket = new ServerSocket(serverProps.getPort())) {
                log.info("Servidor de Calculadora escutando na porta: {}", serverProps.getPort());
                while (true) {
                    Socket clientSocket = serverSocket.accept();
                    new Thread(() -> handleEncryptedClient(clientSocket)).start();
                }
            } catch (IOException e) {
                log.info("Falha ao iniciar o ServerSocket do Calculator", e);
            }
        }).start();
    }

    /**
     * Manipula um cliente conectado que usa comunicação criptografada.
     */
    private void handleEncryptedClient(Socket socket) {
        // Tenta obter as chaves. Se não estiverem prontas, rejeita.
        SecretKey aesKey = keyManagementService.getAesKey();
        SecretKey hmacKey = keyManagementService.getHmacKey();

        if (aesKey == null || hmacKey == null) {
            log.info("Rejeitando conexão. Chaves de criptografia não estão disponíveis.");
            try {
                socket.close();
            } catch (IOException e) {
                log.info("Erro ao fechar socket de cliente rejeitado: {}", e.getMessage());
            }
            return;
        }

        try (socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

            String base64Request = in.readLine(); // Espera o payload em Base64 do Gateway
            if (base64Request == null) {
                log.info("Cliente desconectado antes de enviar dados.");
                return;
            }

            String plainTextRequest;
            String plainTextResponse;

            try {
                // Descriptografa a requisição
                // Usa as chaves dinâmicas (do KDS) que o gateway também usou
                plainTextRequest = Bootstrap.decryptAndVerify(
                        base64Request, aesKey, hmacKey, objectMapper
                );

                // Processa o comando em texto puro
                plainTextResponse = processCommand(plainTextRequest);

            } catch (Exception e) {
                log.info("Falha ao processar requisição segura (provavelmente HMAC/CRC inválido): {}", e.getMessage());
                plainTextResponse = "ERRO: " + e.getMessage();
            }

            // Criptografa a resposta
            try {
                String encryptedResponse = Bootstrap.encryptAndSign(
                        plainTextResponse, aesKey, hmacKey, objectMapper
                );
                out.println(encryptedResponse); // Envia a resposta segura de volta ao gateway
            } catch (Exception e) {
                log.info("Falha CRÍTICA ao criptografar resposta do calculador.", e);
            }

        } catch (IOException e) {
            log.info("Erro ao processar cliente criptografado: {}", e.getMessage());
        }
    }

    /**
     * Processa o comando de cálculo (ex: "SUM 10 5")
     * e chama o CalculationService.
     */
    private String processCommand(String commandLine) {
        String[] parts = commandLine.split(" ");
        if (parts.length != 3) {
            return "ERRO: Formato de comando inválido. Use: <OP> <val1> <val2>";
        }

        try {
            String command = parts[0].toUpperCase();
            double a = Double.parseDouble(parts[1]);
            double b = Double.parseDouble(parts[2]);
            double result;

            switch (command) {
                case "SUM":
                    result = calculationService.sum(a, b);
                    break;
                case "SUB":
                    result = calculationService.sub(a, b);
                    break;
                case "MUL":
                    result = calculationService.mul(a, b);
                    break;
                case "DIV":
                    result = calculationService.div(a, b);
                    break;
                default:
                    return "ERRO: Operação desconhecida. Use SUM, SUB, MUL, ou DIV.";
            }
            // Retorna o resultado como String
            log.info("Cálculo realizado: {} {} {} = {}", command, a, b, result);
            return String.valueOf(result);

        } catch (NumberFormatException e) {
            return "ERRO: Argumentos inválidos. Devem ser números.";
        } catch (IllegalArgumentException e) {
            return "ERRO: " + e.getMessage();
        }
    }
}
