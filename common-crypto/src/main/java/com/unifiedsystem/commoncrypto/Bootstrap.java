package com.unifiedsystem.commoncrypto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.commoncrypto.dto.EncryptedPayload;
import com.unifiedsystem.commoncrypto.dto.ServiceAddress;

import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Utilitário específico para criptografar/descriptografar a comunicação de bootstrap
 * que usa chaves pré-compartilhadas.
 */
public class Bootstrap {

    /**
     * Criptografa e assina a requisição de bootstrap
     */
    public static String encryptAndSign(
            String plainTextCommand,
            SecretKey aesKey,
            SecretKey hmacKey,
            ObjectMapper objectMapper
    ) throws Exception {
        // Prepara a requisição criptografada
        IvParameterSpec iv = CryptoUtil.generateIv();
        byte[] cipherBytes = CryptoUtil.encrypt(plainTextCommand, aesKey, iv);
        byte[] hmacBytes = CryptoUtil.calculateHmac(cipherBytes, hmacKey);
        long crc = CryptoUtil.calculateCrc32(cipherBytes);

        // Monta payload DTO
        EncryptedPayload requestPayload = new EncryptedPayload(
                CryptoUtil.toBase64(iv.getIV()),
                CryptoUtil.toBase64(cipherBytes),
                CryptoUtil.toBase64(hmacBytes),
                crc
        );

        // Serializar para JSON e codifica em Base64
        String jsonRequest = objectMapper.writeValueAsString(requestPayload);

        // DEBUG
        // System.out.println("Requisição Encriptada: " + jsonRequest);

        return CryptoUtil.toBase64(jsonRequest.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Descriptografa e verifica a resposta de bootstrap
     */
    public static String decryptAndVerify(
            String base64Request,
            SecretKey aesKey,
            SecretKey hmacKey,
            ObjectMapper objectMapper
    ) throws Exception {
        // Processa a resposta (descriptografa e verifica)
        String jsonResponse = new String(CryptoUtil.fromBase64(base64Request), StandardCharsets.UTF_8);

        // DEBUG
        // System.out.println("Resposta Encriptada: " + jsonResponse);

        EncryptedPayload responsePayload = objectMapper.readValue(jsonResponse, EncryptedPayload.class);

        byte[] responseCipherBytes = CryptoUtil.fromBase64(responsePayload.data());
        byte[] responseIvBytes = CryptoUtil.fromBase64(responsePayload.iv());
        IvParameterSpec responseIv = new IvParameterSpec(responseIvBytes);

        // Verificar CRC32
        long expectedCrc = CryptoUtil.calculateCrc32(responseCipherBytes);
        if (expectedCrc != responsePayload.crc32()) {
            throw new SecurityException("Falha na verificação de CRC32. Dados corrompidos.");
        }

        // Verificar HMAC (Autenticidade)
        if (!CryptoUtil.verifyHmac(responseCipherBytes, responsePayload.hmac(), hmacKey)) {
            throw new SecurityException("Falha na verificação de HMAC. Mensagem adulterada.");
        }

        // Descriptografa e retorna o texto puro
        return CryptoUtil.decrypt(responsePayload.data(), aesKey, responseIv);
    }

    /**
     * Envia um comando criptografado (AES/HMAC/CRC32) para um backend,
     * espera uma resposta criptografada, descriptografa e a retorna.
     */
    public static String encryptSendAndDecrypt(
            ServiceAddress address,
            String plainTextCommand,
            SecretKey aesKey,
            SecretKey hmacKey,
            ObjectMapper objectMapper
    ) throws Exception {
        // Criptografa o comando
        String encryptedRequest = encryptAndSign(plainTextCommand, aesKey, hmacKey, objectMapper);

        // Envia a requisição criptografada e recebe a resposta criptografada
        String encryptedResponse;
        try (
            Socket socket = new Socket(address.host(), address.port());
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))
        ) {
            out.println(encryptedRequest);
            encryptedResponse = in.readLine();
        }

        if (encryptedResponse == null) {
            throw new IOException("Serviço interno não retornou resposta.");
        }

        // Descriptografa a resposta
        return decryptAndVerify(encryptedResponse, aesKey, hmacKey, objectMapper);
    }
}
