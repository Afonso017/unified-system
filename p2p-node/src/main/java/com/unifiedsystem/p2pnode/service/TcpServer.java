package com.unifiedsystem.p2pnode.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.p2pnode.config.Properties;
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
import java.net.SocketException;

/**
 * Servidor usado por cada instância dos nós P2P. <br>
 * Garante que as comunicações entre os nós sejam seguras.
 */
@Service
@Order(2) // Garante que o servidor inicie após o registro no DNS
public class TcpServer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TcpServer.class);

    private final int port;
    private final FileStorage fileStorage;
    private final RingClient ringClient;
    private final ObjectMapper objectMapper;
    private final SecretKey aesKey;
    private final SecretKey hmacKey;

    public TcpServer(
            Properties properties,
            FileStorage fileStorage,
            RingClient ringClient,
            ObjectMapper objectMapper,
            SecretKey bootstrapAesKey,
            SecretKey bootstrapHmacKey
    ) {
        this.port = properties.getNode().getPort();
        this.fileStorage = fileStorage;
        this.ringClient = ringClient;
        this.objectMapper = objectMapper;
        this.aesKey = bootstrapAesKey;
        this.hmacKey = bootstrapHmacKey;
    }

    @Override
    public void run(ApplicationArguments args) {
        new Thread(this::startServer).start();
    }

    private void startServer() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            log.info("Nó P2P (TCP Seguro) {} iniciado. Escutando na porta: {}", 
                    fileStorage.getNodeId(), port);
            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleSecureClient(clientSocket)).start();
            }
        } catch (IOException e) {
            log.error("Erro fatal no Servidor P2P", e);
        }
    }

    private void handleSecureClient(Socket socket) {
        try (socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            String base64Request;

            while ((base64Request = in.readLine()) != null) {
                String plainTextRequest;
                String plainTextResponse;

                try {
                    // Descriptografar e validar
                    plainTextRequest = Bootstrap.decryptAndVerify(
                            base64Request, aesKey, hmacKey, objectMapper
                    );

                    // Processar o comando
                    plainTextResponse = processP2PCommand(plainTextRequest);

                } catch (Exception e) {
                    log.warn("Mensagem descartada (falha na descriptografia/HMAC): {}", e.getMessage());
                    plainTextResponse = "ERRO: " + e.getMessage();
                }

                // Criptografar e enviar resposta
                try {
                    String encryptedResponse = Bootstrap.encryptAndSign(
                            plainTextResponse, aesKey, hmacKey, objectMapper
                    );
                    out.println(encryptedResponse);
                } catch (Exception e) {
                    log.error("Falha ao criptografar resposta P2P.", e);
                }
            }

            log.info("Cliente P2P desconectado (socket fechado).");

        } catch (SocketException e) {
            log.info("Conexão P2P fechada pelo cliente.");
        } catch (IOException e) {
            log.error("Erro ao processar cliente P2P: {}", e.getMessage());
        }
    }

    /**
     * Lógica principal do anel: responder ou encaminhar.
     */
    private String processP2PCommand(String commandLine) throws Exception {
        log.info("Mensagem recebida: {}", commandLine);
        String[] parts = commandLine.split(" ");
        String command = parts[0].toUpperCase();
        String myNodeId = fileStorage.getNodeId();

        if (!"FIND".equals(command)) {
            log.warn("Comando P2P desconhecido: {}", commandLine);
            return "ERRO: Comando P2P desconhecido. Use: FIND <fileName>";
        }

        String fileName;
        String originatorId;
        String commandToForward; // A mensagem que será encaminhada

        // Verifica se o nó possui o arquivo solicitado
        if (parts.length == 2 || parts.length == 3) {
            fileName = parts[1];
            if (fileStorage.isFileOwner(fileName)) {
                String response = "FOUND: " + fileName + " on node " + myNodeId;
                log.info("Resposta: {}", response);
                return response;
            }
        } else {
            return "ERRO: Formato P2P inválido. Use: FIND <fileName> [originator]";
        }

        // Verifica se a mensagem é originada aqui ou encaminhada
        if (parts.length == 2) {
            originatorId = myNodeId;
            commandToForward = commandLine + " " + originatorId;
            log.info("Mensagem originada aqui. Encaminhando: {}", commandToForward);
            return ringClient.forwardRequest(commandToForward);
        }

        // A mensagem é encaminhada por um nó (não é originada aqui)
        originatorId = parts[2];
        commandToForward = commandLine;

        // Verifica se a mensagem deu a volta completa
        if (myNodeId.equals(originatorId)) {
            String response = "NOT_FOUND: " + fileName + " não encontrado no anel P2P.";
            log.warn("Arquivo {} não encontrado.", fileName);
            return response;
        }

        // Encaminha para o sucessor
        log.info("Encaminhando para o sucessor: {}", commandToForward);
        return ringClient.forwardRequest(commandToForward);
    }
}
