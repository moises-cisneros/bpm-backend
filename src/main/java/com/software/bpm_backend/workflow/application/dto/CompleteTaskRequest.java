package com.software.bpm_backend.workflow.application.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

/**
 * DTO de entrada para PATCH /api/v1/tasks/{taskId}/complete.
 * CLAUDE.md §4: Todo DTO de entrada usa jakarta.validation.
 *
 * formData es un mapa libre cuyas claves/valores son definidos
 * por el formSchema del nodo de la política.
 * Los valores son String desde el cliente; ConditionEvaluator los convierte.
 */
@Data
public class CompleteTaskRequest {

    @NotNull(message = "formData no puede ser nulo")
    private Map<String, Object> formData;
}
