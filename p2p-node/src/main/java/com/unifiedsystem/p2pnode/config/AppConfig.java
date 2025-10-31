package com.unifiedsystem.p2pnode.config;

import com.unifiedsystem.commoncrypto.CryptoUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.crypto.SecretKey;

@Configuration
public class AppConfig {

    @Bean
    public SecretKey bootstrapAesKey(@Value("${bootstrap.security.aes-key}") String aesKeyBase64) {
        return CryptoUtil.aesKeyFromBase64(aesKeyBase64);
    }

    @Bean
    public SecretKey bootstrapHmacKey(@Value("${bootstrap.security.hmac-key}") String hmacKeyBase64) {
        return CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);
    }
}
