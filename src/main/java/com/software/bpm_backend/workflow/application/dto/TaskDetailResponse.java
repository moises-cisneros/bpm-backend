package com.software.bpm_backend.workflow.application.dto;

import lombok.Builder;
import lombok.Getter;
import java.util.List;
import com.software.bpm_backend.policy.domain.model.ActionType;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;

/**
 * DTO completo para ver el detalle de una tarea.
 * Incluye formSchema y actionType para poder trabajar en ella.
 */
@Getter
@Builder
public class TaskDetailResponse {
    private String instanceId;
    private String taskId;
    private String taskName;
    private String nodeId;
    private String departmentId;
    private String clientName;
    private String policyName;
    private String status;
    private String availableAt;
    private String assignedAt;
    private String deadline;
    private List<String> blockedUserIds;
    private boolean overdue;
    private ActionType actionType;
    private List<FormFieldSchema> formSchema;
}
