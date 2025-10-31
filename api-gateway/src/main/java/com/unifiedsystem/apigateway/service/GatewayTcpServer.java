package com.unifiedsystem.apigateway.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unifiedsystem.apigateway.config.Properties;
import com.unifiedsystem.apigateway.dto.DnsRecord;
import com.unifiedsystem.commoncrypto.dto.ServiceAddress;
import com.unifiedsystem.commoncrypto.Bootstrap;
import com.unifiedsystem.commoncrypto.CryptoUtil;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.util.List;

/**
 * Servidor TCP que atua como API Gateway.
 * Roteia requisições para serviços Mini-DNS, Calculadora e P2P,
 * com balanceamento de carga para o serviço de calculadora.
 */
@Service
public class GatewayTcpServer {

    private static final Logger log = LoggerFactory.getLogger(GatewayTcpServer.class);

    /**
     * Variáveis de configuração do Spring
     */
    private final Properties properties;
    private final ObjectMapper objectMapper;

    /**
     * Serviços utilizados pelo Gateway
     */
    private final RoundRobinService roundRobinService;
    private final DnsDiscoveryService dnsDiscoveryService;
    private final KeyManagementService keyManagementService;

    /**
     * Endereços dos serviços descobertos a partir do Mini-DNS
     */
    private ServiceAddress discoveredDirectoryAddress;
    private final ServiceAddress dnsServiceAddress;
    private ServiceAddress p0EntryNodeAddress;

    /**
     * Chaves de segurança injetadas pela configuração do Spring
     */
    private final SecretKey bootstrapAesKey;
    private final SecretKey bootstrapHmacKey;

    /**
     * O Spring injeta as dependências necessárias
     * @param properties Configurações gerais lidas do application.properties
     * @param objectMapper Utilitário para manipulação de JSON
     * @param roundRobinService Serviço de balanceamento de carga usando Round Robin
     * @param dnsDiscoveryService Serviço para descoberta de serviços via Mini-DNS
     * @param keyManagementService Serviço para gerenciar chaves de criptografia
     * @param aesKeyBase64 Chave AES em Base64 para comunicação segura
     * @param hmacKeyBase64 Chave HMAC em Base64 para comunicação segura
     */
    public GatewayTcpServer(
            Properties properties,
            ObjectMapper objectMapper,
            RoundRobinService roundRobinService,
            DnsDiscoveryService dnsDiscoveryService,
            KeyManagementService keyManagementService,
            @Value("${bootstrap.security.aes-key}") String aesKeyBase64,
            @Value("${bootstrap.security.hmac-key}") String hmacKeyBase64
    ) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.roundRobinService = roundRobinService;
        this.dnsDiscoveryService = dnsDiscoveryService;
        this.keyManagementService = keyManagementService;
        this.bootstrapAesKey = CryptoUtil.aesKeyFromBase64(aesKeyBase64);
        this.bootstrapHmacKey = CryptoUtil.hmacKeyFromBase64(hmacKeyBase64);

        // Endereço do Mini-DNS (Bootstrap) definido nas propriedades
        this.dnsServiceAddress = new ServiceAddress(
                properties.getMiniDns().getHost(),
                properties.getMiniDns().getPort()
        );
    }

    /**
     * Inicializa o Gateway: <br>
     * - Descobre o service-directory via Mini-DNS <br>
     * - Descobre o nó p0 do anel P2P via Mini-DNS <br>
     * - Inicia o servidor TCP para escutar requisições dos clientes
     */
    @PostConstruct
    public void initialize() {
        log.info("Inicializando Gateway...");
        log.info("Endereço do Mini-DNS (Bootstrap) definido para: {}:{}",
                dnsServiceAddress.host(), dnsServiceAddress.port());

        try {
            // Descobre o service-directory
            DnsRecord directoryRecord = dnsDiscoveryService.discover("service-directory");
            if (directoryRecord == null) {
                throw new IOException("Falha ao descobrir 'service-directory' no DNS.");
            }

            this.discoveredDirectoryAddress = parseAddress(directoryRecord.address());
            log.info("Endereço do 'service-directory' descoberto em: {}:{}",
                    discoveredDirectoryAddress.host(), discoveredDirectoryAddress.port());

            // Descobre o nó p0 do anel P2P
            DnsRecord p0Record = dnsDiscoveryService.discover("P0");
            if (p0Record == null) {
                throw new IOException("Falha ao descobrir 'p0' (P2P Entry Point) no DNS.");
            }
            this.p0EntryNodeAddress = parseAddress(p0Record.address());
            log.info("Endereço do 'p0' (P2P Entry) descoberto em: {}:{}",
                    p0EntryNodeAddress.host(), p0EntryNodeAddress.port());

            // Inicia o servidor TCP do Gateway em uma nova thread
            new Thread(this::runServer).start();

        } catch (Exception e) {
            log.info("FALHA CRÍTICA NA INICIALIZAÇÃO.", e);
        }
    }

    /**
     * Executa o servidor TCP do Gateway, aceitando conexões de clientes
     */
    private void runServer() {
        int port = properties.getGateway().getTcp().getPort();
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            log.info("API Gateway (TCP) iniciado. Escutando na porta: {}", port);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleClientRequest(clientSocket)).start();
            }
        } catch (IOException e) {
            log.info("Erro fatal no API Gateway TCP", e);
        }
    }

    /**
     * Lida com a requisição criptografada do cliente.
     * Aceita os comandos principais: DNS, CALCULATE, FIND, encaminhando para os serviços apropriados.
     */
    private void handleClientRequest(Socket clientSocket) {
        log.info("Novo cliente conectado: {}", clientSocket.getRemoteSocketAddress());

        try (
            BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)
        ) {
            String base64Request; // A linha recebida (que está criptografada)

            while ((base64Request = in.readLine()) != null) {

                String plainTextRequest;        // O comando descriptografado
                String plainTextResponse = "";  // A resposta a ser enviada (antes de criptografar)

                try {
                    // Descriptografa a requisição do cliente
                    plainTextRequest = Bootstrap.decryptAndVerify(
                            base64Request,
                            bootstrapAesKey,
                            bootstrapHmacKey,
                            objectMapper
                    );
                    log.info("Gateway recebeu requisição: {}", plainTextRequest);

                } catch (Exception e) {
                    log.warn("Falha ao descriptografar requisição do cliente: {}", e.getMessage());
                    plainTextRequest = null; // Indica que a descriptografia falhou
                    plainTextResponse = "ERRO: " + e.getMessage();
                }

                // Processa o comando (apenas se a descriptografia foi bem-sucedida)
                if (plainTextRequest != null) {
                    // Extrai o comando principal e o payload
                    String[] parts = plainTextRequest.split(" ", 2);
                    String command = parts[0].toUpperCase();
                    String payload = (parts.length > 1) ? parts[1] : "";

                    try {
                        // Define para qual serviço a requisição será roteada
                        // Envia somente o payload (sem o comando principal)
                        switch (command) {
                            case "DNS" -> {
                                log.info("Roteando para Mini-DNS: {}", payload);

                                // Envia requisição criptografada para o Mini-DNS e obtém a resposta
                                plainTextResponse = Bootstrap.encryptSendAndDecrypt(
                                        dnsServiceAddress,
                                        payload,
                                        bootstrapAesKey,
                                        bootstrapHmacKey,
                                        objectMapper
                                );
                            }

                            // Chama o serviço de cálculo aplicando o balanceamento de carga
                            case "CALCULATE" -> {
                                log.info("Processando requisição de cálculo segura...");
                                plainTextResponse = handleCalculationRequest(payload);
                            }

                            case "FIND" -> {
                                log.info("Roteando para Anel P2P (via p0): {}", plainTextRequest);

                                if (p0EntryNodeAddress == null) {
                                    plainTextResponse = "ERRO: O anel P2P não está disponível (p0 não encontrado).";
                                } else {
                                    // Os nós P2P esperam o comando completo (ex: "FIND arquivo25")
                                    // O P2P usa as chaves Bootstrap, assim como o DNS
                                    plainTextResponse = Bootstrap.encryptSendAndDecrypt(
                                            p0EntryNodeAddress,
                                            plainTextRequest, // Envia o comando completo
                                            bootstrapAesKey,
                                            bootstrapHmacKey,
                                            objectMapper
                                    );
                                }
                            }

                            default -> {
                                log.warn("Comando principal desconhecido recebido: {}", command);
                                plainTextResponse = "ERRO: Comando principal desconhecido. Use DNS, CALCULATE ou FIND.";
                            }
                        }
                    } catch (Exception e) {
                        log.error("Erro ao processar comando '{}': {}", command, e.getMessage());
                        plainTextResponse = "ERRO: Falha interna ao processar comando.";
                    }
                }

                // Criptografa e envia a resposta final ao cliente
                try {
                    String encryptedResponse = Bootstrap.encryptAndSign(
                            plainTextResponse,
                            bootstrapAesKey,
                            bootstrapHmacKey,
                            objectMapper
                    );
                    out.println(encryptedResponse);
                } catch (Exception e) {
                    log.error("Falha CRÍTICA ao criptografar resposta final para o cliente.", e);
                }
            }

            log.info("Cliente (seguro) desconectado: {}", clientSocket.getRemoteSocketAddress());

        } catch (SocketException e) {
            log.warn("Conexão com o cliente perdida (SocketException): {}", e.getMessage());
        } catch (IOException e) {
            log.warn("Erro ao comunicar com o cliente: {}", e.getMessage());
        } finally {
            try {
                if (!clientSocket.isClosed()) clientSocket.close();
            } catch (IOException e) {
                log.warn("Erro ao fechar o socket do cliente: {}", e.getMessage());
            }
        }
    }

    /**
     * Lógica de balanceamento de carga para a descoberta de serviços.
     * Primeiro chama o service-directory para obter as instâncias do calculator-service,
     * depois escolhe uma instância via Round Robin e encaminha a requisição de cálculo.
     */
    private String handleCalculationRequest(String calcPayload) {
        if (discoveredDirectoryAddress == null) {
            log.info("Serviço de diretório indisponível.");
            return "ERRO: Serviço de diretório indisponível.";
        }

        // Envia requisição segura para o service-directory, solicitando instâncias do calculator-service
        String jsonResponse;
        try {
            jsonResponse = Bootstrap.encryptSendAndDecrypt(
                    discoveredDirectoryAddress,
                    "DISCOVER calculator",
                    bootstrapAesKey,
                    bootstrapHmacKey,
                    objectMapper
            );
        } catch (Exception e) {
            log.info("Falha na comunicação segura com o service-directory", e);
            return "ERRO: Falha ao contactar o service-directory.";
        }

        if (jsonResponse.startsWith("ERRO")) {
            return "ERRO: Falha ao contactar o service-directory.";
        }

        // Obtém as chaves de criptografia para o calculator-service
        SecretKey aesKey = keyManagementService.getCalculatorAesKey();
        SecretKey hmacKey = keyManagementService.getCalculatorHmacKey();

        if (aesKey == null || hmacKey == null) {
            log.info("Chaves de criptografia para o 'calculator-service' não estão disponíveis.");
            return "ERRO: Falha na configuração de segurança interna.";
        }

        // Faz o parse da resposta JSON para obter a lista de instâncias
        List<String> instances;
        try {
            instances = objectMapper.readValue(jsonResponse, new TypeReference<>() {});
        } catch (IOException e) {
            log.info("Falha ao fazer parse da resposta do directory: {}", jsonResponse, e);
            return "ERRO: Resposta inválida do service-directory.";
        }

        // Escolhe a próxima instância usando Round Robin
        ServiceAddress targetInstance = roundRobinService.getNextInstance(instances);
        if (targetInstance == null) {
            return "ERRO: Nenhuma instância da calculadora disponível.";
        }

        // Encaminha a requisição criptografada para a instância escolhida
        log.info("Redirecionando cálculo para {}:{}", targetInstance.host(), targetInstance.port());
        try {
            return Bootstrap.encryptSendAndDecrypt(
                    targetInstance,
                    calcPayload,
                    aesKey,
                    hmacKey,
                    objectMapper
            );
        } catch (Exception e) {
            log.info("Falha na comunicação segura com {}:{}",
                    targetInstance.host(), targetInstance.port(), e);
            return "ERRO: Falha ao processar requisição segura - " + e.getMessage();
        }
    }

    /**
     * Converte um endereço (ex: "host:port" ou "http://host:port")
     * em um ServiceAddress.
     */
    private ServiceAddress parseAddress(String fullAddress) throws Exception {
        String host;
        int port;
        try {
            // Garante que tenha um protocolo para o parser de URI funcionar
            String parsableAddress = fullAddress;
            if (!parsableAddress.startsWith("http://") && !parsableAddress.startsWith("tcp://")) {
                parsableAddress = "http://" + parsableAddress;
            }
            URI uri = new URI(parsableAddress);
            host = uri.getHost();
            port = uri.getPort();

            if (host == null || port == -1) {
                throw new Exception("Host ou Porta inválidos");
            }
            return new ServiceAddress(host, port);

        } catch (Exception e) {
            // Fallback se for apenas "host:port"
            log.info("Formato de URI inválido ('{}'), tentando fallback 'host:port'", fullAddress);
            try {
                String[] parts = fullAddress.split(":");
                host = parts[0];
                port = Integer.parseInt(parts[1]);
                return new ServiceAddress(host, port);
            } catch (Exception ex) {
                log.info("FALHA CRÍTICA: Não foi possível parsear o endereço: {}", fullAddress);
                throw new Exception("Não foi possível parsear: " + fullAddress, ex);
            }
        }
    }
}
