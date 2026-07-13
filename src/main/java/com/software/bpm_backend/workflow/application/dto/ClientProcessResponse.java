package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ClientProcessResponse {
    private String processId;
    private String policyName;
    private String status;
    private String expectedEndDate;
    private String assignedOfficialName;
}
