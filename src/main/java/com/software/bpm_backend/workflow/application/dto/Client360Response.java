package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Data;
import java.util.List;

@Data
@Builder
public class Client360Response {
    private String clientId;
    private String clientName;
    private String clientEmail;
    private boolean isActive;
    private List<ClientProcessResponse> activeProcesses;
    private List<ClientProcessResponse> completedProcesses;
}
