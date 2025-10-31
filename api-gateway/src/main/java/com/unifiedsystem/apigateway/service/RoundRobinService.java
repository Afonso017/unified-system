package com.unifiedsystem.apigateway.service;

import com.unifiedsystem.commoncrypto.dto.ServiceAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Serviço que implementa a lógica de Round Robin para seleção de instâncias de serviço.
 */
@Service
public class RoundRobinService {

    private final Logger logger = LoggerFactory.getLogger(RoundRobinService.class);

    private final AtomicInteger counter = new AtomicInteger(0);

    /**
     * Escolhe um endereço da lista usando Round Robin e faz o parse.
     * @param instances Lista de endereços (ex: ["http://calc1:8090", "http://calc2:8091"])
     * @return Um objeto ServiceAddress (ex: host="calc1", port=8090)
     */
    @SuppressWarnings("JavadocLinkAsPlainText")
    public ServiceAddress getNextInstance(List<String> instances) {
        if (instances == null || instances.isEmpty()) {
            return null;
        }

        // Lógica do round robin
        int index = counter.getAndIncrement() % instances.size();
        String addressString = instances.get(index);

        // Faz o parse do host e da porta a partir da string de endereço
        // Formato esperado: http://host:port
        try {
            URI uri = new URI(addressString);
            String host = uri.getHost();
            int port = uri.getPort();

            if (host == null || port == -1) {
                throw new URISyntaxException(addressString, "Formato de endereço inválido");
            }

            return new ServiceAddress(host, port);
        } catch (URISyntaxException e) {
            logger.error(e.getMessage(), e);
            return null;
        }
    }
}
