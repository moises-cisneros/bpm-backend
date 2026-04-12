package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * DTO de respuesta para el endpoint POST /api/v1/tasks/{taskId}/claim.
 * CLAUDE.md §4: Los DTOs de respuesta son clases separadas de los @Document.
 * Nunca exponer el documento de MongoDB directamente en la respuesta HTTP.
 */
@Getter
@Builder
public class ClaimTaskResponse {

    private String instanceId;

    private String taskId;

    private String assigneeId;

    private String departmentName;

    private String status;

    private String message;
}
