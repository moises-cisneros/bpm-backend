package com.software.bpm_backend.dashboard.application.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class DepartmentStatusResponse {
    private String departmentId;
    private String departmentName;
    private String colorCode;
    private List<DepartmentUserStatusResponse> users;
}
