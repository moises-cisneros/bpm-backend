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
    private String email;
    private String firstName;
    private String lastName;
    private String phone;
    
    private UserRole role;
    
    private com.software.bpm_backend.workflow.domain.model.SystemUser.DepartmentRef department;
    
    @com.fasterxml.jackson.annotation.JsonProperty("isActive")
    private boolean isActive;
    
    @com.fasterxml.jackson.annotation.JsonProperty("pendingTasksCount")
    public int getPendingTasksCount() {
        return 0; // Default or mapped if needed
    }
    private String deactivationReason;
    private Instant deactivatedAt;
}
