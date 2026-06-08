package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.application.dto.AdminTaskKpiResponse;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GetAdminTasksKpiUseCase {

    private final ProcessInstanceRepository processInstanceRepository;
    private final PolicyRepository policyRepository;

    public List<AdminTaskKpiResponse> execute() {
        List<ProcessInstance> instances = processInstanceRepository.findByStatus(InstanceStatus.ACTIVE);
        if (instances.isEmpty()) {
            return List.of();
        }

        Map<String, Policy> policyMap = policyRepository.findAllById(
                instances.stream()
                        .filter(i -> i.getPolicy() != null && i.getPolicy().getPolicyId() != null)
                        .map(i -> i.getPolicy().getPolicyId())
                        .distinct()
                        .toList()
        ).stream().collect(Collectors.toMap(Policy::getId, Function.identity()));

        List<AdminTaskKpiResponse> response = new ArrayList<>();
        Instant now = Instant.now();
        for (ProcessInstance instance : instances) {
            String policyName = policyMap.containsKey(instance.getPolicy().getPolicyId())
                    ? policyMap.get(instance.getPolicy().getPolicyId()).getName()
                    : "Política desconocida";
            for (TaskRecord task : instance.getTaskRecords()) {
                if (task.getStatus() == TaskStatus.COMPLETED || task.getStatus() == TaskStatus.SKIPPED) {
                    continue;
                }
                boolean overdue = task.getDeadline() != null && now.isAfter(task.getDeadline());
                response.add(AdminTaskKpiResponse.builder()
                        .instanceId(instance.getId())
                        .taskId(task.getId())
                        .nodeId(task.getNodeId())
                        .departmentId(task.getDepartment().getDeptId())
                        .assigneeId(task.getAssigneeId())
                        .clientName(instance.getCustomer().getName())
                        .policyName(policyName)
                        .status(task.getStatus().name())
                        .assignedAt(task.getAssignedAt() != null ? task.getAssignedAt().toString() : null)
                        .deadline(task.getDeadline() != null ? task.getDeadline().toString() : null)
                        .overdue(overdue)
                        .build());
            }
        }
        return response;
    }
}
