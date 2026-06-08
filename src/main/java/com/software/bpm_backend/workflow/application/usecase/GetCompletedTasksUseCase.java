package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.application.dto.TaskSummaryResponse;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class GetCompletedTasksUseCase {

    private final MongoTemplate mongoTemplate;
    private final PolicyRepository policyRepository;

    public List<TaskSummaryResponse> execute(String userId) {
        // Find tasks completed by this user
        Criteria elemMatchCriteria = Criteria.where("status").is(TaskStatus.COMPLETED.name())
                .and("assigneeId").is(userId);

        Query query = new Query(Criteria.where("taskRecords").elemMatch(elemMatchCriteria));
        List<ProcessInstance> instances = mongoTemplate.find(query, ProcessInstance.class);

        if (instances.isEmpty()) {
            return List.of();
        }

        List<String> policyIds = instances.stream()
                .filter(i -> i.getPolicy() != null && i.getPolicy().getPolicyId() != null)
                .map(i -> i.getPolicy().getPolicyId())
                .distinct()
                .toList();

        Map<String, Policy> policyMap = policyRepository.findAllById(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));

        List<TaskSummaryResponse> result = new ArrayList<>();

        for (ProcessInstance instance : instances) {
            String pId = instance.getPolicy() != null ? instance.getPolicy().getPolicyId() : null;
            String policyName = pId != null && policyMap.containsKey(pId) ? policyMap.get(pId).getName() : "Política desconocida";

            instance.getTaskRecords().stream()
                    .filter(tr -> tr.getStatus() == TaskStatus.COMPLETED && userId.equals(tr.getAssigneeId()))
                    .forEach(tr -> result.add(
                            TaskSummaryResponse.builder()
                                    .instanceId(instance.getId())
                                    .taskId(tr.getId())
                                    .actionDescription(tr.getName() != null ? tr.getName() : "Tarea sin nombre")
                                    .departmentId(tr.getDepartment() != null ? tr.getDepartment().getDeptId() : null)
                                    .policyName(policyName)
                                    .status(tr.getStatus().name())
                                    .deadline(tr.getDeadline() != null ? tr.getDeadline().toString() : null)
                                    .overdue(tr.getDeadline() != null && Instant.now().isAfter(tr.getDeadline()))
                                    .build()
                    ));
        }

        return result;
    }
}
