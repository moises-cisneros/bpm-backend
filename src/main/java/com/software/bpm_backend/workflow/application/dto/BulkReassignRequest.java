package com.software.bpm_backend.workflow.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * DTO de request para reasignación masiva de tareas (BE-53).
 * Muta el assigneeId de todas las tareas PENDING/IN_PROGRESS del usuario saliente.
 */
@Data
public class BulkReassignRequest {

    @NotBlank(message = "El userId del usuario saliente es obligatorio.")
    private String fromUserId;

    @NotBlank(message = "El userId del nuevo responsable es obligatorio.")
    private String toUserId;
}
