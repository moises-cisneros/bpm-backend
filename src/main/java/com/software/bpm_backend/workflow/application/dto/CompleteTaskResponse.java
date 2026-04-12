package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * DTO de respuesta para PATCH /api/v1/tasks/{taskId}/complete.
 * CLAUDE.md §4: Los DTOs de respuesta son clases separadas de los @Document.
 * Nunca exponer ProcessInstance ni TaskRecord directamente.
 */
@Getter
@Builder
public class CompleteTaskResponse {

    private String instanceId;

    private String taskId;

    /** Estado del TaskRecord tras la operación — siempre "COMPLETED" en éxito */
    private String taskStatus;

    /** Estado de la ProcessInstance — "ACTIVE" o "COMPLETED" si era la última tarea */
    private String instanceStatus;

    private String message;
}
