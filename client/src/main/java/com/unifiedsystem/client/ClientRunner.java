package com.unifiedsystem.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;

/**
 * Cliente que pode operar em dois modos: <br>
 * 1. Shell interativo para enviar comandos ao API-Gateway. <br>
 * 2. Ouvinte passivo para receber atualizações de push do Mini-DNS. <br>
 * Lê as chaves de bootstrap do application.properties, a partir de variáveis de ambiente. <br>
 * É possível simular um cliente malicioso alterando essas chaves.
 */
@Component
public class ClientRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ClientRunner.class);

    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;
    private final ObjectMapper objectMapper;

    public ClientRunner(
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.objectMapper = objectMapper;
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }

    @Override
    public void run(String... args) {
        Scanner scanner = new Scanner(System.in);
        System.out.println("Selecione o modo de operação:");
        System.out.println("  1. Shell Interativo (Conectar ao API Gateway)");
        System.out.println("  2. Ouvinte de Push DNS (Conectar ao Mini-DNS)");
        System.out.print("Modo (1 ou 2): ");

        String mode = scanner.nextLine();

        if ("1".equals(mode)) {
            runInteractiveShell();
        } else if ("2".equals(mode)) {
            runDnsPushListener();
        } else {
            log.error("Modo inválido. Encerrando.");
        }
    }

    /**
     * MODO 1: Conecta ao API-Gateway (8080) e envia comandos.
     */
    private void runInteractiveShell() {
        String host = "localhost";
        int port = 8080;

        try (
            Socket socket = new Socket(host, port);
            BufferedReader serverIn = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter serverOut = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in))
        ) {
            System.out.println("Conectado em " + host + ":" + port);
            System.out.println("Digite 'sair' para encerrar a conexão.");
            String line; // O comando em texto puro

            while ((line = stdin.readLine()) != null) {
                if ("sair".equalsIgnoreCase(line.trim())) break;

                String encryptedResponse;
                String plaintextResponse;

                try {
                    // Criptografa e envia a requisição
                    String encryptedRequest = Bootstrap.encryptAndSign(
                            line, bootstrapAesKey, bootstrapHmacKey, objectMapper
                    );

                    serverOut.println(encryptedRequest); // Envia o payload seguro

                    // Recebe e descriptografa a resposta
                    encryptedResponse = serverIn.readLine();
                    if (encryptedResponse == null) {
                        System.out.println("Servidor desconectado.");
                        break;
                    }

                    plaintextResponse = Bootstrap.decryptAndVerify(
                            encryptedResponse, bootstrapAesKey, bootstrapHmacKey, objectMapper
                    );

                    System.out.println("Resposta: " + plaintextResponse);

                } catch (Exception e) {
                    log.error("ERRO na comunicação segura: {}", e.getMessage());
                }
            }
        } catch (IOException e) {
            log.error("Erro de Conexão: {}", e.getMessage());
        }
        System.out.println("Shell interativo encerrado.");
    }

    /**
     * MODO 2: Conecta ao Mini-DNS e escuta passivamente.
     */
    private void runDnsPushListener() {
        String host = "localhost";
        int port = 8085; // Porta de Push

        System.out.println("Conectando ao Servidor de Push DNS em " + host + ":" + port);

        try (
            Socket socket = new Socket(host, port);
            BufferedReader serverIn = new BufferedReader(new InputStreamReader(socket.getInputStream()))
        ) {
            System.out.println("Aguardando atualizações de registro DNS...");
            String base64Request; // A mensagem criptografada recebida

            while ((base64Request = serverIn.readLine()) != null) {
                try {
                    // Descriptografa e verifica o payload recebido
                    String plainTextUpdate = Bootstrap.decryptAndVerify(
                            base64Request,
                            bootstrapAesKey,
                            bootstrapHmacKey,
                            objectMapper
                    );

                    System.out.println("[ATUALIZAÇÃO DNS RECEBIDA]: " + plainTextUpdate);

                } catch (Exception e) {
                    log.warn("Falha ao descriptografar atualização de push: {}", e.getMessage());
                }
            }
        } catch (IOException e) {
            log.error("Erro no ouvinte de push DNS: {}", e.getMessage());
        }
        System.out.println("Ouvinte DNS encerrado.");
    }
}
