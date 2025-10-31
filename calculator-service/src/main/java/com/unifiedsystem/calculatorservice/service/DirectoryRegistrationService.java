package com.unifiedsystem.calculatorservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.calculatorservice.config.Properties;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

/**
 * Serviço responsável por registrar e deletar o serviço de cálculo
 * no service-directory durante o ciclo de vida da aplicação. <br>
 * O Docker cria duas instâncias deste serviço, fazendo com que o serviço
 * calculator-service possua duas entradas no service-directory.
 */
@Service
public class DirectoryRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(DirectoryRegistrationService.class);

    private final Properties.Registration registrationProps;
    private final Properties.ServiceDirectory directoryProps;

    // Chaves de segurança injetadas
    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;
    private final ObjectMapper objectMapper;

    public DirectoryRegistrationService(
            Properties properties,
            ObjectMapper objectMapper,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.registrationProps = properties.getCalculator().getRegistration();
        this.directoryProps = properties.getServiceDirectory();
        this.objectMapper = objectMapper;
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }

    /**
     * Roda após o Spring iniciar. Registra este serviço no diretório.
     */
    @PostConstruct
    public void register() {
        String command = String.format("REGISTER %s %s",
                registrationProps.getName(), registrationProps.getAddress());

        log.info("Tentando registrar no diretório: {}", command);
        String response = sendCommand(command);
        log.info("Resposta do diretório (Registro): {}", response);
    }

    /**
     * Roda antes do Spring desligar. Remove este serviço do diretório.
     */
    @PreDestroy
    public void delete() {
        String command = String.format("DELETE %s %s",
                registrationProps.getName(), registrationProps.getAddress());

        log.info("Tentando deletar do diretório: {}", command);
        String response = sendCommand(command);
        log.info("Resposta do diretório: {}", response);
    }

    /**
     * Abre uma conexão TCP com o service-directory, envia um comando e lê a resposta.
     */
    private String sendCommand(String command) {
        try {
            // Criptografa o comando
            String encryptedRequest = Bootstrap.encryptAndSign(
                    command, bootstrapAesKey, bootstrapHmacKey, objectMapper
            );

            // Envia o comando criptografado e lê a resposta
            String encryptedResponse = getEncryptedResponse(encryptedRequest);

            // Descriptografa a resposta
            return Bootstrap.decryptAndVerify(
                    encryptedResponse, bootstrapAesKey, bootstrapHmacKey, objectMapper
            );

        } catch (Exception e) {
            log.error("Erro ao comunicar com o service-directory seguro em {}:{}",
                    directoryProps.getHost(), directoryProps.getPort(), e);
            return "ERRO: " + e.getMessage();
        }
    }

    private String getEncryptedResponse(String encryptedRequest) throws IOException {
        String encryptedResponse;
        try (
            Socket socket = new Socket(directoryProps.getHost(), directoryProps.getPort());
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))
        ) {
            out.println(encryptedRequest);
            encryptedResponse = in.readLine();
        }

        if (encryptedResponse == null) {
            throw new IOException("Serviço de diretório não retornou resposta.");
        }
        return encryptedResponse;
    }
}
