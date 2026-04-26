package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AdminTaskKpiResponse {
    private String instanceId;
    private String taskId;
    private String nodeId;
    private String departmentId;
    private String assigneeId;
    private String clientName;
    private String policyName;
    private String status;
    private String assignedAt;
    private String deadline;
    private boolean overdue;
}
