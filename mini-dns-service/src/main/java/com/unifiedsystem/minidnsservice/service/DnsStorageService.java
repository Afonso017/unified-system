package com.unifiedsystem.minidnsservice.service;

import com.unifiedsystem.minidnsservice.dto.DnsRecord;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Serviço para armazenar e gerenciar registros DNS em memória.
 */
@Service
public class DnsStorageService {

    // Usamos ConcurrentHashMap para garantir thread-safety
    private final Map<String, String> dnsMap = new ConcurrentHashMap<>();

    /**
     * Registra ou atualiza um registro DNS.
     * @param record O registro a ser salvo.
     */
    public void register(DnsRecord record) {
        if (record == null || record.name() == null || record.address() == null) {
            return;
        }
        dnsMap.put(record.name(), record.address());
    }

    /**
     * Retorna o endereço para um nome específico.
     * @param name O nome a ser resolvido.
     * @return O endereço, ou null se não encontrado.
     */
    public String resolve(String name) {
        return dnsMap.get(name);
    }

    /**
     * Retorna todos os registros DNS.
     * @return Uma coleção de todos os registros.
     */
    public Collection<DnsRecord> listAll() {
        return dnsMap.entrySet().stream()
            .map(entry -> new DnsRecord(entry.getKey(), entry.getValue()))
            .toList();
    }

    public void remove(String name) {
        dnsMap.remove(name);
    }
}
