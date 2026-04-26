package com.software.bpm_backend.dashboard.application.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class DepartmentUserStatusResponse {
    private String userId;
    private String email;
    private String fullName;
    private boolean assigned;
}
