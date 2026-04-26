package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * DTO ligero para listas de tareas (Available, Assigned, Completed).
 * Evita devolver el formSchema completo para optimizar la carga (Lazy Loading).
 */
@Getter
@Builder
public class TaskSummaryResponse {
    private String instanceId;
    private String taskId;
    private String policyName;
    private String actionDescription; // Mapeado de taskName
    private String status;
    private String deadline;
    private boolean overdue;
    private String departmentId; // Necesario para identificar de donde es
}
