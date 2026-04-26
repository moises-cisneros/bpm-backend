package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Colección: process_instances
 * Representa un trámite activo iniciado a partir de una política publicada.
 * El historial de tareas (taskRecords) se embebe para evitar N+1 — ARCHITECTURE §1.3.
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 */
@Document(collection = "process_instances")
@Getter
@Setter
@Builder
public class ProcessInstance {

    @Id
    private String id;

    /** Referencia a la política (ID de auditoría) */
    private String policyId;

    private Integer policyVersion;

    private String clientName;

    private InstanceStatus status;

    private Instant createdAt;

    /** Fecha de publicación de la política base (UTC). */
    private Instant publishedAt;

    /** Fecha global de vencimiento de la instancia (UTC). */
    private Instant expiresAt;

    /** Mapa nodeId -> duración SLA en minutos copiado desde la política publicada. */
    private Map<String, Integer> slaConfiguration;

    /** Historial completo de tareas embebidas */
    private List<TaskRecord> taskRecords;
}
