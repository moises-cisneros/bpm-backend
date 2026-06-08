package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.application.dto.TaskDetailResponse;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class GetTaskDetailUseCase {

    private final MongoTemplate mongoTemplate;
    private final PolicyRepository policyRepository;

    public TaskDetailResponse execute(String taskId) {
        Query query = new Query(Criteria.where("taskRecords._id").is(taskId));
        ProcessInstance instance = mongoTemplate.findOne(query, ProcessInstance.class);

        if (instance == null) {
            throw new IllegalArgumentException("Task not found");
        }

        Optional<TaskRecord> taskRecordOpt = instance.getTaskRecords().stream()
                .filter(tr -> tr.getId().equals(taskId))
                .findFirst();

        if (taskRecordOpt.isEmpty()) {
            throw new IllegalArgumentException("Task not found inside instance");
        }

        TaskRecord tr = taskRecordOpt.get();

        String policyName = "Política desconocida";
        if (instance.getPolicy() != null && instance.getPolicy().getPolicyId() != null) {
            Policy policy = policyRepository.findById(instance.getPolicy().getPolicyId()).orElse(null);
            if (policy != null) {
                policyName = policy.getName();
            }
        }

        return TaskDetailResponse.builder()
                .instanceId(instance.getId())
                .taskId(tr.getId())
                .taskName(tr.getName() != null ? tr.getName() : "Tarea sin nombre")
                .nodeId(tr.getNodeId())
                .departmentId(tr.getDepartment() != null ? tr.getDepartment().getDeptId() : null)
                .clientName(instance.getCustomer() != null ? instance.getCustomer().getName() : null)
                .policyName(policyName)
                .status(tr.getStatus().name())
                .availableAt(tr.getStartedAt() != null ? tr.getStartedAt().toString() : null)
                .assignedAt(tr.getAssignedAt() != null ? tr.getAssignedAt().toString() : null)
                .deadline(tr.getDeadline() != null ? tr.getDeadline().toString() : null)
                .blockedUserIds(tr.getBlockedUserIds())
                .overdue(tr.getDeadline() != null && Instant.now().isAfter(tr.getDeadline()))
                .actionType(tr.getActionType())
                .formSchema(tr.getFormSchema())
                .build();
    }
}
