package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Caso de uso para reasignación masiva de tareas de un usuario saliente (BE-52/53).
 *
 * ARCHITECTURE §Épica 9 — CU-20 Delegación Organizacional:
 * - GET /api/v1/tasks/pending?userId={id} — listar tareas PENDING/IN_PROGRESS de un usuario.
 * - POST /api/v1/tasks/bulk-reassign — mutar masivamente assigneeId y notificar por STOMP.
 *
 * Se activa contextualmente cuando se desactiva un funcionario o se le reasigna departamento.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BulkReassignTasksUseCase {

    private final ProcessInstanceRepository processInstanceRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Lista todas las tareas PENDING o IN_PROGRESS del usuario saliente (BE-52).
     *
     * @param userId Email/ID del usuario saliente
     * @return Lista de summaries de tareas pendientes (processId + taskId + nodeId + status)
     */
    public List<PendingTaskSummary> getPendingTasksByUser(String userId) {
        List<PendingTaskSummary> result = new ArrayList<>();

        for (ProcessInstance instance : processInstanceRepository.findAll()) {
            if (instance.getTaskRecords() == null) continue;

            for (TaskRecord task : instance.getTaskRecords()) {
                if (userId.equals(task.getAssigneeId())
                        && (TaskStatus.PENDING.equals(task.getStatus())
                        || TaskStatus.IN_PROGRESS.equals(task.getStatus()))) {
                    result.add(PendingTaskSummary.builder()
                            .processInstanceId(instance.getId())
                            .taskId(task.getId())
                            .nodeId(task.getNodeId())
                            .taskName(task.getName())
                            .departmentId(task.getDepartment() != null ? task.getDepartment().getDeptId() : null)
                            .status(task.getStatus().name())
                            .deadline(task.getDeadline())
                            .build());
                }
            }
        }

        log.info("[BULK-REASSIGN] Usuario '{}' tiene {} tareas pendientes.", userId, result.size());
        return result;
    }

    /**
     * Reasigna masivamente las tareas de un usuario saliente a un nuevo usuario (BE-53).
     *
     * @param fromUserId Email/ID del usuario saliente
     * @param toUserId   Email/ID del nuevo responsable
     * @return Resumen de la operación
     */
    public BulkReassignResult bulkReassign(String fromUserId, String toUserId) {
        int reassigned = 0;
        List<String> taskIds = new ArrayList<>();

        for (ProcessInstance instance : processInstanceRepository.findAll()) {
            if (instance.getTaskRecords() == null) continue;

            boolean modified = false;
            for (TaskRecord task : instance.getTaskRecords()) {
                if (fromUserId.equals(task.getAssigneeId())
                        && (TaskStatus.PENDING.equals(task.getStatus())
                        || TaskStatus.IN_PROGRESS.equals(task.getStatus()))) {

                    task.setAssigneeId(toUserId);
                    task.setAssignedAt(Instant.now());
                    taskIds.add(task.getId());
                    modified = true;
                    reassigned++;

                    // BE-53: Notificar al nuevo responsable por STOMP
                    messagingTemplate.convertAndSend("/topic/tasks/" + toUserId, Map.of(
                            "event", "TASK_REASSIGNED",
                            "taskId", task.getId(),
                            "taskName", task.getName() != null ? task.getName() : "Tarea",
                            "processInstanceId", instance.getId(),
                            "fromUserId", fromUserId,
                            "reassignedAt", Instant.now().toString()
                    ));
                }
            }

            if (modified) {
                processInstanceRepository.save(instance);
            }
        }

        log.info("[BULK-REASSIGN] {} tareas reasignadas de '{}' a '{}'.", reassigned, fromUserId, toUserId);

        return BulkReassignResult.builder()
                .fromUserId(fromUserId)
                .toUserId(toUserId)
                .totalReassigned(reassigned)
                .taskIds(taskIds)
                .build();
    }

    // -------------------------------------------------------------------------
    // DTOs de respuesta (internos al dominio de workflow)
    // -------------------------------------------------------------------------

    @lombok.Builder
    @lombok.Getter
    public static class PendingTaskSummary {
        private String processInstanceId;
        private String taskId;
        private String nodeId;
        private String taskName;
        private String departmentId;
        private String status;
        private Instant deadline;
    }

    @lombok.Builder
    @lombok.Getter
    public static class BulkReassignResult {
        private String fromUserId;
        private String toUserId;
        private int totalReassigned;
        private List<String> taskIds;
    }
}
