package com.unifiedsystem.servicedirectory.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Serviço de armazenamento para registro, deleção e descoberta de serviços. <br>
 * Gerencia um mapa thread-safe de serviços e suas instâncias. <br>
 * Cada serviço pode ter múltiplas instâncias (endereços). <br>
 * Utiliza ConcurrentHashMap e CopyOnWriteArrayList para garantir a segurança em ambientes concorrentes.
 */
@Service
public class Storage {

    private static final Logger log = LoggerFactory.getLogger(Storage.class);

    // Mapa: "calculator" -> ["http://calc1:8090", "http://calc2:8091"]
    private final Map<String, List<String>> serviceMap = new ConcurrentHashMap<>();

    /**
     * Registra uma nova instância de serviço.
     */
    public void register(String serviceName, String address) {
        // Garante que a lista exista
        serviceMap.putIfAbsent(serviceName, new CopyOnWriteArrayList<>());
        List<String> addresses = serviceMap.get(serviceName);

        if (!addresses.contains(address)) {
            addresses.add(address);
            log.info("Instância registrada: {} -> {}", serviceName, address);
        }
    }

    /**
     * Deleta uma instância de serviço.
     */
    public void delete(String serviceName, String address) {
        List<String> addresses = serviceMap.get(serviceName);
        if (addresses != null) {
            if (addresses.remove(address)) {
                log.info("Instância deletada: {} -> {}", serviceName, address);
            }
            if (addresses.isEmpty()) {
                serviceMap.remove(serviceName);
                log.info("Serviço removido (sem instâncias): {}", serviceName);
            }
        }
    }

    /**
     * Descobre as instâncias de um serviço.
     */
    public List<String> discover(String serviceName) {
        List<String> addresses = serviceMap.getOrDefault(serviceName, Collections.emptyList());
        log.info("Descoberta solicitada para '{}'. Encontrado: {}", serviceName, addresses);
        return addresses;
    }
}
