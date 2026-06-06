package com.software.bpm_backend.document.application;

import com.software.bpm_backend.document.domain.model.AuditAction;
import com.software.bpm_backend.document.domain.model.DocumentAuditLog;
import com.software.bpm_backend.document.infrastructure.persistence.DocumentAuditLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Servicio de auditoría documental inmutable (BE-34, ADR-006).
 *
 * REGLA DE ORO: Solo se puede llamar a log() — nunca delete() ni update() sobre audit logs.
 * La inmutabilidad es garantizada por este servicio al solo exponer métodos de escritura
 * y por el rol MongoDB de la aplicación (sin acceso a deleteOne/updateOne en document_audit_logs).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditLogService {

    private final DocumentAuditLogRepository auditLogRepository;

    /**
     * Registra una entrada inmutable en el log de auditoría (BE-34).
     *
     * @param userId            ID del usuario que realizó la acción
     * @param documentId        ID del documento afectado
     * @param processInstanceId ID del trámite
     * @param action            Tipo de acción (VIEW, UPLOAD, MODIFY, DELETE)
     * @param nodeId            ID del nodo activo en el momento de la acción
     * @param ipOrigin          IP de origen del request HTTP
     */
    public DocumentAuditLog log(String userId,
                                 String documentId,
                                 String processInstanceId,
                                 AuditAction action,
                                 String nodeId,
                                 String ipOrigin) {
        DocumentAuditLog entry = DocumentAuditLog.builder()
                .documentId(documentId)
                .processInstanceId(processInstanceId)
                .userId(userId)
                .action(action)
                .nodeId(nodeId)
                .timestamp(Instant.now())
                .ipOrigin(ipOrigin != null ? ipOrigin : "unknown")
                .build();

        DocumentAuditLog saved = auditLogRepository.save(entry);
        log.debug("[AUDIT] action={}, documentId={}, userId={}, processId={}, nodeId={}",
                action, documentId, userId, processInstanceId, nodeId);
        return saved;
    }

    /**
     * Consulta logs de auditoría con filtros combinados (BE-36).
     * Solo accesible por ADMINISTRADOR.
     *
     * @param documentId        Filtro por documento (nullable)
     * @param userId            Filtro por usuario (nullable)
     * @param action            Filtro por tipo de acción (nullable)
     * @param from              Inicio del rango temporal (nullable)
     * @param to                Fin del rango temporal (nullable)
     * @return Lista de logs que cumplen los filtros
     */
    public List<DocumentAuditLog> query(String documentId,
                                         String userId,
                                         AuditAction action,
                                         Instant from,
                                         Instant to) {
        // Implementación con filtrado progresivo en memoria para flexibilidad
        // En producción con volumen alto: usar MongoTemplate con Criteria dinámicos
        List<DocumentAuditLog> all;

        if (documentId != null && !documentId.isBlank()) {
            if (from != null && to != null) {
                all = auditLogRepository.findByDocumentIdAndTimestampBetween(documentId, from, to);
            } else {
                all = auditLogRepository.findByDocumentId(documentId);
            }
        } else if (userId != null && !userId.isBlank()) {
            all = auditLogRepository.findByUserId(userId);
        } else if (action != null) {
            all = auditLogRepository.findByAction(action);
        } else {
            all = auditLogRepository.findAll();
        }

        // Aplicar filtros adicionales en memoria
        return all.stream()
                .filter(l -> userId == null || userId.isBlank() || userId.equals(l.getUserId()))
                .filter(l -> action == null || action == l.getAction())
                .filter(l -> from == null || !l.getTimestamp().isBefore(from))
                .filter(l -> to == null || !l.getTimestamp().isAfter(to))
                .toList();
    }
}
