package com.software.bpm_backend.document.infrastructure.persistence;

import com.software.bpm_backend.document.domain.model.AuditAction;
import com.software.bpm_backend.document.domain.model.DocumentAuditLog;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Repositorio para la colección 'document_audit_logs' (ADR-006, BE-33).
 *
 * REGLA: Solo se usa save() — NUNCA delete() ni update() sobre esta colección.
 * La inmutabilidad se garantiza a nivel de aplicación y de rol MongoDB.
 */
@Repository
public interface DocumentAuditLogRepository extends MongoRepository<DocumentAuditLog, String> {

    List<DocumentAuditLog> findByDocumentId(String documentId);

    List<DocumentAuditLog> findByUserId(String userId);

    List<DocumentAuditLog> findByAction(AuditAction action);

    List<DocumentAuditLog> findByDocumentIdAndTimestampBetween(
            String documentId, Instant from, Instant to);

    /**
     * Query para el endpoint GET /api/audit-logs con filtros combinados (BE-36).
     * Todos los parámetros son opcionales en el controller; aquí solo se define la versión
     * sin filtros de fecha para consulta base.
     */
    List<DocumentAuditLog> findByDocumentIdAndUserIdAndAction(
            String documentId, String userId, AuditAction action);
}
