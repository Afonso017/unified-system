package com.unifiedsystem.commoncrypto.dto;

/** DTO para o payload encriptado */
public record EncryptedPayload(
        String iv,
        String data,
        String hmac,
        long crc32
) {}
