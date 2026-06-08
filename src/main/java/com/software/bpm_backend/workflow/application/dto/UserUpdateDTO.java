package com.software.bpm_backend.workflow.application.dto;

import com.software.bpm_backend.workflow.domain.model.UserRole;
import lombok.Data;

import java.util.List;

@Data
public class UserUpdateDTO {
    private String fullName;
    private String password;
    private List<UserRole> roles;
    private List<com.software.bpm_backend.workflow.domain.model.SystemUser.DepartmentRef> departments;
}
