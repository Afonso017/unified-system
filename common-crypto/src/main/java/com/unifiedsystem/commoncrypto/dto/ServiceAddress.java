package com.unifiedsystem.commoncrypto.dto;

/** DTO simples para guardar o host/porta de um serviço registrado */
public record ServiceAddress(
        String host,
        int port
) {}
