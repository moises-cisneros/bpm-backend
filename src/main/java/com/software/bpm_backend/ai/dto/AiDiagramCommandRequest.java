package com.software.bpm_backend.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * DTO de entrada del frontend (Angular / Flutter) para el endpoint
 * POST /api/v1/ai/diagram/command.
 *
 * El cliente solo envía el prompt y el policyId — NUNCA envía
 * availableDepartments (los inyecta el backend desde MongoDB).
 *
 * CLAUDE.md §4: Todo DTO de entrada usa jakarta.validation.
 */
@Data
public class AiDiagramCommandRequest {

    @NotBlank(message = "prompt no puede estar vacío")
    private String prompt;

    @NotNull(message = "policyId es obligatorio")
    @NotBlank(message = "policyId no puede estar vacío")
    private String policyId;
}
