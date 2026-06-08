package com.software.bpm_backend.analytics.application.dto;

import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.List;

@Getter
@Setter
@Builder
public class Client360Response {
    
    private String clientId;
    private String clientName;
    private String clientEmail;
    private boolean isActive;

    private List<ProcessSummary> activeProcesses;
    private List<ProcessSummary> completedProcesses;

    @Getter
    @Setter
    @Builder
    public static class ProcessSummary {
        private String processId;
        private String policyName;
        private InstanceStatus status;
        private Instant startDate;
        private Instant expectedEndDate;
        private List<String> activeNodes;
    }
}
