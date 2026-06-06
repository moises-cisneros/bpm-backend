package com.software.bpm_backend.document.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Colección: document_audit_logs — INMUTABLE (BE-33, ADR-006).
 *
 * REGLA DE ORO: No existen operaciones UPDATE ni DELETE sobre esta colección.
 * El rol MongoDB de la aplicación excluye explícitamente deleteOne/updateOne.
 * Solo se permiten insertOne y find.
 *
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "document_audit_logs")
@Getter
@Setter
@Builder
@CompoundIndexes({
    @CompoundIndex(name = "idx_doc_timestamp", def = "{'documentId': 1, 'timestamp': -1}"),
    @CompoundIndex(name = "idx_user_timestamp", def = "{'userId': 1, 'timestamp': -1}")
})
public class DocumentAuditLog {

    @Id
    private String id;

    /** ID del documento auditado */
    private String documentId;

    /** ID del trámite al que pertenece el documento */
    private String processInstanceId;

    /** ID del usuario que realizó la acción */
    private String userId;

    /** Tipo de acción realizada */
    private AuditAction action;

    /** ID del nodo activo cuando se realizó la acción */
    private String nodeId;

    /** Marca de tiempo de la acción (UTC) — inmutable */
    private Instant timestamp;

    /** Dirección IP de origen de la petición */
    private String ipOrigin;
}
