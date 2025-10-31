package com.unifiedsystem.p2pnode.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "root")
public class Properties {
    private Node node = new Node();
    private MiniDns miniDns = new MiniDns();

    @Data
    public static class Node {
        private String id;
        private int port;
        private String successorHost;
        private int successorPort;
        private int filesStart;
        private int filesEnd;
    }

    @Data
    public static class MiniDns {
        private String host;
        private int port;
    }
}
