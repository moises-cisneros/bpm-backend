package com.software.bpm_backend.policy.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreatePolicyRequest {

    @NotBlank(message = "name es requerido")
    @Size(max = 120, message = "name no puede superar 120 caracteres")
    private String name;

    @Size(max = 500, message = "description no puede superar 500 caracteres")
    private String description;
}
