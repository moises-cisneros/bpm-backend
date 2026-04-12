package com.software.bpm_backend.workflow.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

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

    /** Historial completo de tareas embebidas */
    private List<TaskRecord> taskRecords;
}
