package com.software.bpm_backend.workflow.application.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * DTO de request para desactivar un usuario (soft-delete) (BE-50).
 * El motivo es obligatorio para trazabilidad organizacional.
 */
@Data
public class DeactivateUserRequest {

    @NotBlank(message = "El motivo de desactivación es obligatorio.")
    private String reason;
}
