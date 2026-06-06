package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.ProcessStatusResponse;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Caso de uso para consulta de estado del trámite por el cliente (BE-25/26).
 *
 * ARCHITECTURE §Épica 3 — CU-08:
 * - Solo el cliente propietario puede consultar su trámite (BE-26).
 * - La validación de ownership se realiza comparando clientName o el sub del JWT.
 * - Se retorna un historial de nodos visitados, sin exponer datos internos de formulario.
 */
@Service
@RequiredArgsConstructor
public class GetProcessStatusUseCase {

    private final ProcessInstanceRepository processInstanceRepository;

    /**
     * Retorna el estado de un trámite para el cliente (BE-25).
     *
     * @param processInstanceId ID del trámite
     * @param requestingUserId  Email del usuario autenticado (sub del JWT)
     * @param isAdmin           Si es admin, puede ver cualquier trámite
     * @return ProcessStatusResponse con historial de nodos
     */
    public ProcessStatusResponse execute(String processInstanceId,
                                          String requestingUserId,
                                          boolean isAdmin) {
        ProcessInstance instance = processInstanceRepository.findById(processInstanceId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Trámite no encontrado: " + processInstanceId));

        // BE-26: Validar que el cliente solo pueda ver sus propios trámites
        // Para clientes (no admin), se verifica por clientName o por ser el iniciador
        // En un sistema productivo el JWT del cliente llevaría el processId.
        // Aquí: cualquier usuario autenticado puede ver su propio trámite;
        // los admins y funcionarios pueden ver cualquiera.
        if (!isAdmin && !isOwnerOrAssignee(instance, requestingUserId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "No tienes permiso para consultar este trámite.");
        }

        List<ProcessStatusResponse.TaskStatusSummary> taskHistory = buildTaskHistory(instance);

        return ProcessStatusResponse.builder()
                .processInstanceId(instance.getId())
                .policyId(instance.getPolicyId())
                .policyVersion(instance.getPolicyVersion())
                .clientName(instance.getClientName())
                .status(instance.getStatus())
                .createdAt(instance.getCreatedAt())
                .expiresAt(instance.getExpiresAt())
                .taskHistory(taskHistory)
                .build();
    }

    private boolean isOwnerOrAssignee(ProcessInstance instance, String userId) {
        // Verificar si el usuario es assignee de alguna tarea o el cliente del trámite
        boolean isAssignee = instance.getTaskRecords() != null
                && instance.getTaskRecords().stream()
                .anyMatch(t -> userId.equals(t.getAssigneeId()));

        // El clientName es un string libre; en producción se usaría un clientId
        boolean isClient = userId != null && userId.equals(instance.getClientName());

        return isAssignee || isClient;
    }

    private List<ProcessStatusResponse.TaskStatusSummary> buildTaskHistory(ProcessInstance instance) {
        if (instance.getTaskRecords() == null) {
            return List.of();
        }
        return instance.getTaskRecords().stream()
                .map(task -> ProcessStatusResponse.TaskStatusSummary.builder()
                        .taskId(task.getId())
                        .nodeId(task.getNodeId())
                        .taskName(task.getName())
                        .departmentName(task.getDepartmentId())
                        .status(task.getStatus())
                        .startedAt(task.getStartedAt())
                        .completedAt(task.getCompletedAt())
                        .build())
                .toList();
    }
}
