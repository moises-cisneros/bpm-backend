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
    private boolean isActive;
    private String deactivationReason;
    private Instant deactivatedAt;
}
