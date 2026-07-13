package com.software.bpm_backend.workflow.application.dto;

import com.software.bpm_backend.workflow.domain.model.UserRole;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/**
 * DTO de respuesta de usuario. NUNCA expone passwordHash.
 */
@Data
@Builder
public class UserDTO {
    private String id;
    @com.fasterxml.jackson.annotation.JsonProperty("correo")
    private String email;
    
    @com.fasterxml.jackson.annotation.JsonProperty("nombre")
    private String firstName;
    
    @com.fasterxml.jackson.annotation.JsonProperty("apellido")
    private String lastName;
    
    @com.fasterxml.jackson.annotation.JsonProperty("telefono")
    private String phone;
    
    @com.fasterxml.jackson.annotation.JsonIgnore
    private UserRole role;
    
    @com.fasterxml.jackson.annotation.JsonProperty("departamento")
    private com.software.bpm_backend.workflow.domain.model.SystemUser.DepartmentRef department;
    
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean isActive;
    
    @com.fasterxml.jackson.annotation.JsonProperty("rol")
    public String getRol() {
        if (role == null) return "DESCONOCIDO";
        return switch (role) {
            case ROLE_ADMIN -> "ADMINISTRADOR";
            case ROLE_FUNCIONARIO -> "FUNCIONARIO";
            case ROLE_CLIENTE -> "CLIENTE";
            default -> role.name();
        };
    }
    
    @com.fasterxml.jackson.annotation.JsonProperty("estado")
    public String getEstado() {
        return isActive ? "ACTIVO" : "INACTIVO";
    }
    
    @com.fasterxml.jackson.annotation.JsonProperty("pendingTasksCount")
    public int getPendingTasksCount() {
        return 0; // Default or mapped if needed
    }
    private String deactivationReason;
    private Instant deactivatedAt;
}
