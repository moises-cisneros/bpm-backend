package com.software.bpm_backend.workflow.application.dto;

import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.List;

/**
 * DTO de respuesta para GET /api/v1/processes/{id}/status (BE-25).
 * Incluye estado del trámite e historial de nodos/tareas para el cliente.
 */
@Getter
@Setter
@Builder
public class ProcessStatusResponse {

    private String processInstanceId;
    private String policyId;
    private Integer policyVersion;
    private String clientName;
    private InstanceStatus status;
    private Instant createdAt;
    private Instant expiresAt;

    /** Historial de nodos visitados — visibilidad pública para el cliente */
    private List<TaskStatusSummary> taskHistory;

    @Getter
    @Setter
    @Builder
    public static class TaskStatusSummary {
        private String taskId;
        private String nodeId;
        private String taskName;
        private String departmentName;
        private com.software.bpm_backend.workflow.domain.model.TaskStatus status;
        private Instant startedAt;
        private Instant completedAt;
    }
}
