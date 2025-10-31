package com.unifiedsystem.keydistribution.service;

import com.unifiedsystem.commoncrypto.CryptoUtil;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serviço para armazenamento e gerenciamento de chaves criptográficas.
 */
@Service
public class KeyStorageService {

    private final Map<String, SecretKey> aesKeys = new ConcurrentHashMap<>();
    private final Map<String, SecretKey> hmacKeys = new ConcurrentHashMap<>();

    public void generateAndStoreKeys(String clientId) throws NoSuchAlgorithmException {
        SecretKey aesKey = CryptoUtil.generateAesKey();
        SecretKey hmacKey = CryptoUtil.generateHmacKey();

        aesKeys.put(clientId, aesKey);
        hmacKeys.put(clientId, hmacKey);
    }

    public Optional<SecretKey> getAesKey(String clientId) {
        return Optional.ofNullable(aesKeys.get(clientId));
    }

    public Optional<SecretKey> getHmacKey(String clientId) {
        return Optional.ofNullable(hmacKeys.get(clientId));
    }
}
