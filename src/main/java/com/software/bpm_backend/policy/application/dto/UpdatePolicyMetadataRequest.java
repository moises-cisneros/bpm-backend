package com.software.bpm_backend.policy.application.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdatePolicyMetadataRequest {

    @Size(max = 120, message = "name no puede superar 120 caracteres")
    private String name;

    @Size(max = 500, message = "description no puede superar 500 caracteres")
    private String description;

    @AssertTrue(message = "Debe enviar al menos uno de estos campos: name o description")
    public boolean hasAtLeastOneField() {
        return name != null || description != null;
    }
}
