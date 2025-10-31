package com.unifiedsystem.apigateway.dto;

/**
 * Record usado para representar um serviço no DNS.
 * @param name nome do serviço
 * @param address endereço do serviço (host:porta)
 */
public record DnsRecord(
        String name,
        String address
) {}
