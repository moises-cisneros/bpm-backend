package com.software.bpm_backend.workflow.application.dto;

import com.software.bpm_backend.workflow.domain.model.UserRole;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class UserDTO {
    private String id;
    private String email;
    private String fullName;
    private List<UserRole> roles;
    private List<String> departmentIds;
}
