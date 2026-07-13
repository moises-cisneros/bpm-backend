package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.UnclaimTaskResponse;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class UnclaimTaskUseCase {

    private final ProcessInstanceRepository processInstanceRepository;

    public UnclaimTaskResponse execute(String taskId, String userId) {
        ProcessInstance instance = processInstanceRepository.findByTaskRecordsId(taskId)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró trámite con la tarea " + taskId));

        TaskRecord task = instance.getTaskRecords().stream()
                .filter(t -> t.getId().equals(taskId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Tarea no encontrada en la instancia"));

        if (task.getStatus() != TaskStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("La tarea no está en estado IN_PROGRESS. Estado actual: " + task.getStatus());
        }

        if (!userId.equals(task.getAssigneeId())) {
            throw new IllegalArgumentException("La tarea no está asignada a este usuario");
        }

        // Atomicity requirement from DocPolicy.md logic
        task.setStatus(TaskStatus.AVAILABLE);
        task.setAssigneeId(null);
        task.setStartedAt(null);
        task.setCompletedAt(null);
        
        processInstanceRepository.save(instance);
        log.info("[UNCLAIM] Tarea '{}' devuelta a la bandeja por el usuario '{}'", taskId, userId);

        return UnclaimTaskResponse.builder()
                .taskId(taskId)
                .message("Tarea devuelta a la bandeja correctamente")
                .taskStatus("AVAILABLE")
                .build();
    }
}
