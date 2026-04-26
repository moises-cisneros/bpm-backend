package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ReassignTaskResponse {
    private String instanceId;
    private String taskId;
    private String status;
    private String message;
}
