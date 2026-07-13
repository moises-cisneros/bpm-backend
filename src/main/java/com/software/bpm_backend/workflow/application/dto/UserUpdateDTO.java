package com.software.bpm_backend.workflow.application.dto;

import com.software.bpm_backend.workflow.domain.model.UserRole;
import lombok.Data;

import java.util.List;

@Data
public class UserUpdateDTO {
    private String firstName;
    private String lastName;
    private String phone;
    private String password;
    private UserRole role;
    private com.software.bpm_backend.workflow.domain.model.SystemUser.DepartmentRef department;
}
