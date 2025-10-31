package com.unifiedsystem.commoncrypto;

import javax.crypto.SecretKey;
import java.util.Base64;

/**
 * Classe para gerar e exibir chaves criptográficas em Base64.
 * As chaves são geradas localmente e depois copiadas para o arquivo .env, lido pelo Docker e Spring
 */
public class KeyGenerator {
    public static void main(String[] args) throws Exception {
        SecretKey aesKey = CryptoUtil.generateAesKey();
        String aesBase64 = Base64.getEncoder().encodeToString(aesKey.getEncoded());
        System.out.println("--- Chave AES-128 (AES/CBC) (16 Bytes) Variável (DNS_AES_KEY) ---");
        System.out.println(aesBase64);

        SecretKey hmacKey = CryptoUtil.generateHmacKey();
        String hmacBase64 = Base64.getEncoder().encodeToString(hmacKey.getEncoded());
        System.out.println("\n--- Chave HMAC-SHA256 (32 Bytes) Variável (DNS_HMAC_KEY) ---");
        System.out.println(hmacBase64);
    }
}
