package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.ReassignTaskResponse;
import com.software.bpm_backend.workflow.domain.exception.TaskNotFoundException;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class ReassignTaskUseCase {

    private final ProcessInstanceRepository processInstanceRepository;

    public ReassignTaskResponse execute(String taskId, String adminUserId, int newDeadlineMinutes) {
        for (ProcessInstance instance : processInstanceRepository.findAll()) {
            for (TaskRecord task : instance.getTaskRecords()) {
                if (!taskId.equals(task.getId())) {
                    continue;
                }

                String previousAssignee = task.getAssigneeId();
                if (previousAssignee != null
                        && !previousAssignee.isBlank()
                        && task.getBlockedUserIds().stream().noneMatch(previousAssignee::equals)) {
                    task.getBlockedUserIds().add(previousAssignee);
                }

                task.setStatus(TaskStatus.AVAILABLE);
                task.setAssigneeId(null);
                task.setAssignedAt(null);
                task.setStartedAt(Instant.now());
                task.setDeadline(Instant.now().plusSeconds(newDeadlineMinutes * 60L));
                processInstanceRepository.save(instance);

                return ReassignTaskResponse.builder()
                        .instanceId(instance.getId())
                        .taskId(taskId)
                        .status(TaskStatus.AVAILABLE.name())
                        .message("Tarea reasignada por " + adminUserId + " y penalización aplicada al usuario previo.")
                        .build();
            }
        }

        throw new TaskNotFoundException(taskId);
    }
}
