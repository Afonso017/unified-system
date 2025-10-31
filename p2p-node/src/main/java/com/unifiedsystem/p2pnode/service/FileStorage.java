package com.unifiedsystem.p2pnode.service;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Serviço que gerencia o armazenamento de arquivos no nó.
 */
@Service
public class FileStorage {

    @Getter
    private final String nodeId;
    private final int filesStart;
    private final int filesEnd;

    public FileStorage(
            @Value("${root.node.id}") String nodeId,
            @Value("${root.node.files-start}") int filesStart,
            @Value("${root.node.files-end}") int filesEnd
    ) {
        this.nodeId = nodeId;
        this.filesStart = filesStart;
        this.filesEnd = filesEnd;
    }

    /**
     * Verifica se este nó é o responsável pelo arquivo
     */
    public boolean isFileOwner(String fileName) {
        try {
            // Extrai o número do nome do arquivo
            int fileId = Integer.parseInt(fileName.replaceAll("[^0-9]", ""));
            // Verifica se o ID está no intervalo deste nó
            return fileId >= filesStart && fileId <= filesEnd;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
