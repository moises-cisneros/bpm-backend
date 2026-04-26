package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * DTO de respuesta para GET /api/v1/tasks/available.
 * Proyección plana de un TaskRecord AVAILABLE para el tablero Pull del funcionario.
 *
 * CLAUDE.md §4: Los DTOs de respuesta son clases separadas de los @Document.
 * Nunca exponer ProcessInstance ni TaskRecord directamente.
 */
@Getter
@Builder
public class AvailableTaskResponse {

    /** ID de la ProcessInstance que contiene esta tarea */
    private String instanceId;

    /** ID único del TaskRecord embebido */
    private String taskId;

    /** ID del nodo del grafo de la política */
    private String nodeId;

    /** ID del departamento responsable de esta tarea (ObjectId de MongoDB) */
    private String departmentId;

    /** Nombre del cliente que inició el trámite */
    private String clientName;

    /** Nombre de la política de origen */
    private String policyName;

    /** Estado de la tarea (siempre "AVAILABLE" en este endpoint) */
    private String status;

    /** Timestamp ISO 8601 de cuándo la tarea pasó a AVAILABLE */
    private String availableAt;
}
