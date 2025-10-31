package com.unifiedsystem.p2pnode.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.p2pnode.config.Properties;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

/**
 * Cliente para comunicação com o nó sucessor no anel.
 */
@Service
public class RingClient {

    private final String successorHost;
    private final int successorPort;
    private final SecretKey aesKey;
    private final SecretKey hmacKey;
    private final ObjectMapper objectMapper;

    public RingClient(
            Properties properties,
            ObjectMapper objectMapper,
            SecretKey bootstrapAesKey,
            SecretKey bootstrapHmacKey
    ) {
        this.successorHost = properties.getNode().getSuccessorHost();
        this.successorPort = properties.getNode().getSuccessorPort();
        this.objectMapper = objectMapper;
        this.aesKey = bootstrapAesKey;
        this.hmacKey = bootstrapHmacKey;
    }

    /**
     * Encaminha um comando (já em texto puro) para o próximo nó no anel.
     * Retorna a resposta (em texto puro) do nó sucessor.
     */
    public String forwardRequest(String plainTextCommand) throws Exception {
        
        // Criptografa o comando
        String encryptedRequest = Bootstrap.encryptAndSign(
                plainTextCommand, aesKey, hmacKey, objectMapper
        );

        String encryptedResponse;
        try (
            Socket socket = new Socket(successorHost, successorPort);
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))
        ) {
            // Envia
            out.println(encryptedRequest);
            // Recebe
            encryptedResponse = in.readLine();
        }

        if (encryptedResponse == null) {
            throw new IOException("Nó sucessor não retornou resposta.");
        }

        // Descriptografa e retorna
        return Bootstrap.decryptAndVerify(
                encryptedResponse, aesKey, hmacKey, objectMapper
        );
    }
}
