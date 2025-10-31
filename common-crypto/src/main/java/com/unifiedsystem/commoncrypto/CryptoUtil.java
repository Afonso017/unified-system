package com.unifiedsystem.commoncrypto;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.zip.CRC32;

/**
 * Utilitários de criptografia para AES, HMAC e CRC32.
 */
public class CryptoUtil {

    private static final String AES_INSTANCE = "AES/CBC/PKCS5Padding";
    private static final String HMAC_INSTANCE = "HmacSHA256";
    private static final int AES_KEY_SIZE = 128;
    private static final int IV_SIZE = 16;

    // Geração de chaves AES
    public static SecretKey generateAesKey() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(AES_KEY_SIZE);
        return keyGen.generateKey();
    }

    // Geração de chaves HMAC
    public static SecretKey generateHmacKey() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance(HMAC_INSTANCE);
        keyGen.init(256);
        return keyGen.generateKey();
    }

    // Gera um IV aleatório para AES
    public static IvParameterSpec generateIv() {
        byte[] iv = new byte[IV_SIZE];
        new SecureRandom().nextBytes(iv);
        return new IvParameterSpec(iv);
    }

    public static byte[] encrypt(String plainText, SecretKey key, IvParameterSpec iv)
            throws Exception
    {
        Cipher cipher = Cipher.getInstance(AES_INSTANCE);
        cipher.init(Cipher.ENCRYPT_MODE, key, iv);
        return cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
    }

    public static String decrypt(String base64CipherText, SecretKey key, IvParameterSpec iv)
            throws Exception
    {
        byte[] cipherBytes = fromBase64(base64CipherText);
        Cipher cipher = Cipher.getInstance(AES_INSTANCE);
        cipher.init(Cipher.DECRYPT_MODE, key, iv);
        byte[] plainBytes = cipher.doFinal(cipherBytes);
        return new String(plainBytes, StandardCharsets.UTF_8);
    }

    // Hashing com HMAC
    public static byte[] calculateHmac(byte[] data, SecretKey hmacKey)
            throws NoSuchAlgorithmException, InvalidKeyException
    {
        Mac mac = Mac.getInstance(HMAC_INSTANCE);
        mac.init(hmacKey);
        return mac.doFinal(data);
    }

    public static boolean verifyHmac(byte[] data, String base64Hmac, SecretKey hmacKey)
            throws Exception
    {
        byte[] expectedHmac = fromBase64(base64Hmac);
        byte[] calculatedHmac = calculateHmac(data, hmacKey);
        // Comparação segura contra timing attacks
        return MessageDigest.isEqual(expectedHmac, calculatedHmac);
    }

    // Checksum CRC32
    public static long calculateCrc32(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    // Utilitários Base64 e conversão de chave
    public static String toBase64(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    public static byte[] fromBase64(String base64String) {
        return Base64.getDecoder().decode(base64String);
    }

    public static String toBase64(SecretKey key) {
        return toBase64(key.getEncoded());
    }

    public static SecretKey aesKeyFromBase64(String base64Key) {
        byte[] decodedKey = fromBase64(base64Key);
        return new SecretKeySpec(decodedKey, 0, decodedKey.length, "AES");
    }

    public static SecretKey hmacKeyFromBase64(String base64Key) {
        byte[] decodedKey = fromBase64(base64Key);
        return new SecretKeySpec(decodedKey, 0, decodedKey.length, HMAC_INSTANCE);
    }
}
