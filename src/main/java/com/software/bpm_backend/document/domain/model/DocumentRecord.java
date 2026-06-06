package com.software.bpm_backend.document.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Colección: documents
 * Almacena metadata de archivos subidos a AWS S3 para un trámite.
 * El contenido binario vive en S3; aquí solo se persiste la metadata.
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 *
 * ARCHITECTURE §9 — Gestión Documental con AWS S3:
 * - s3Key: tramites/{processId}/{uuid}/{filename}
 * - La URL firmada se genera bajo demanda (TTL 15 min).
 */
@Document(collection = "documents")
@Getter
@Setter
@Builder
public class DocumentRecord {

    @Id
    private String id;

    /** ID del trámite al que pertenece este documento */
    @Indexed
    private String processInstanceId;

    /** ID del nodo del flujo en el que fue subido */
    private String nodeId;

    /** Nombre original del archivo */
    private String name;

    /** MIME type del archivo (ej: application/pdf, image/png) */
    private String mimeType;

    /** Clave S3: tramites/{processId}/{uuid}/{filename} */
    private String s3Key;

    /** Nombre del bucket S3 */
    private String s3Bucket;

    /** ID del usuario (funcionario) que subió el archivo */
    private String uploadedBy;

    /** Marca de tiempo de la subida (UTC) */
    private Instant uploadedAt;

    /** Versión del documento (comienza en 1, incrementa en cada resubida) */
    @Builder.Default
    private Integer version = 1;
}
