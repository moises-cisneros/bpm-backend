package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

import com.software.bpm_backend.policy.domain.model.ActionType;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;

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

    /** Nombre de la tarea (acción específica de la política) */
    private String taskName;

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

    /** Timestamp ISO 8601 de cuándo el usuario actual la reclamó (si aplica). */
    private String assignedAt;

    /** Timestamp ISO 8601 de deadline SLA de la tarea. */
    private String deadline;

    /** IDs de usuarios bloqueados/penalizados para esta tarea. */
    private List<String> blockedUserIds;

    /** Marca visual para clientes cuando la tarea ya está vencida. */
    private boolean overdue;

    /** Tipo de acción. */
    private ActionType actionType;

    /** Schema del formulario dinámico. */
    private List<FormFieldSchema> formSchema;
}
