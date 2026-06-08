package com.software.bpm_backend.document.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.gjerull.etherpad.client.EPLiteClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.Map;
import java.time.Instant;

/**
 * Servicio para integración con la API de Etherpad (BE-36A, BE-36C).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EtherpadService {

    @Value("${etherpad.api.url}")
    private String etherpadUrl;
    
    @Value("${etherpad.api.key}")
    private String etherpadApiKey;
    
    private EPLiteClient client;
    private final DocumentService documentService;
    
    @PostConstruct
    public void init() {
        this.client = new EPLiteClient(etherpadUrl, etherpadApiKey);
    }
    
    /**
     * BE-36A: Cliente HTTP para API de Etherpad: crear Author, Session, Group y Pad.
     */
    public Map<String, String> createCollaborativeSession(String processInstanceId, String userId, String userName) {
        log.info("[ETHERPAD] Creando sesión colaborativa para trámite: {}", processInstanceId);
        
        // 1. Crear Author
        Map<String, Object> authorResponse = client.createAuthorIfNotExistsFor(userId, userName);
        String authorId = authorResponse.get("authorID").toString();
        
        // 2. Crear Group asociado al trámite
        Map<String, Object> groupResponse = client.createGroupIfNotExistsFor(processInstanceId);
        String groupId = groupResponse.get("groupID").toString();
        
        // 3. Crear Pad
        String padName = "documento_colaborativo";
        String padId = groupId + "$" + padName;
        try {
            client.createGroupPad(groupId, padName, "Documento Colaborativo - Trámite: " + processInstanceId + "\n\n");
            log.info("[ETHERPAD] Pad creado exitosamente: {}", padId);
        } catch (Exception e) {
            log.info("[ETHERPAD] El Pad ya existe o hubo un problema leve: {}", e.getMessage());
        }
        
        // 4. Crear Session (1 hora de validez)
        long validUntil = Instant.now().plusSeconds(3600).getEpochSecond();
        Map<String, Object> sessionResponse = client.createSession(groupId, authorId, validUntil);
        String sessionId = sessionResponse.get("sessionID").toString();
        
        return Map.of(
            "authorId", authorId,
            "groupId", groupId,
            "padId", padId,
            "sessionId", sessionId,
            "etherpadUrl", etherpadUrl + "/p/" + padId
        );
    }
    
    /**
     * BE-36C: Sincronizar contenido final de Etherpad hacia bucket S3 preservando auditoría.
     */
    public void syncPadToS3(String padId, String processInstanceId, String nodeId, String userId, String ipOrigin) {
        log.info("[ETHERPAD] Sincronizando pad {} hacia S3 para el trámite {}", padId, processInstanceId);
        try {
            Map<String, Object> textResponse = client.getText(padId);
            String content = textResponse.get("text").toString();
            byte[] contentBytes = content.getBytes();
            
            String filename = "documento_colaborativo_" + processInstanceId + ".txt";
            
            documentService.uploadDocumentBytes(
                    contentBytes,
                    filename,
                    "text/plain",
                    processInstanceId,
                    nodeId,
                    userId,
                    ipOrigin
            );
            log.info("[ETHERPAD] Sincronización exitosa.");
        } catch (Exception e) {
            log.error("[ETHERPAD] Error al sincronizar el pad hacia S3: {}", e.getMessage(), e);
            throw new RuntimeException("Error al sincronizar documento colaborativo a S3", e);
        }
    }
}
