package com.software.bpm_backend.workflow.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * DTO de request para registro público de clientes (BE-54).
 * Exclusivo para rol CLIENTE — los roles superiores están bloqueados.
 */
@Data
public class ClientRegisterRequest {

    @Email(message = "El email debe ser válido.")
    @NotBlank(message = "El email es obligatorio.")
    private String email;

    @NotBlank(message = "La contraseña es obligatoria.")
    @Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres.")
    private String password;

    @NotBlank(message = "El nombre completo es obligatorio.")
    private String fullName;

    private String phone;
}
