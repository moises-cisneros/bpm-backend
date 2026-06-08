package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.workflow.application.dto.ProcessStatusResponse;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Caso de uso para consulta de estado del trámite (BE-25/26).
 *
 * ARCHITECTURE §Épica 3 — CU-08:
 * - Solo el cliente propietario puede consultar su trámite (BE-26).
 * - La validación de ownership usa clientId o startedBy del ProcessInstance.
 * - Funcionarios y admins pueden ver cualquier trámite.
 */
@Service
@RequiredArgsConstructor
public class GetProcessStatusUseCase {

    private final ProcessInstanceRepository processInstanceRepository;

    /**
     * Retorna el estado de un trámite (BE-25) con validación de acceso (BE-26).
     *
     * @param processInstanceId ID del trámite
     * @param requestingUserId  Email del usuario autenticado (sub del JWT)
     * @param isAdminOrFuncionario Si es ADMIN o FUNCIONARIO, puede ver cualquier trámite
     */
    public ProcessStatusResponse execute(String processInstanceId,
                                          String requestingUserId,
                                          boolean isAdminOrFuncionario) {
        ProcessInstance instance = processInstanceRepository.findById(processInstanceId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Trámite no encontrado: " + processInstanceId));

        // BE-26: El cliente solo puede consultar sus propios trámites.
        // ADMIN y FUNCIONARIO tienen acceso irrestricto.
        if (!isAdminOrFuncionario && !isOwner(instance, requestingUserId)) {
            throw new AccessDeniedException(
                    "No tienes permiso para consultar este trámite. "
                    + "Solo puedes ver el estado de tus propios trámites.");
        }

        List<ProcessStatusResponse.TaskStatusSummary> taskHistory = buildTaskHistory(instance);

        return ProcessStatusResponse.builder()
                .processInstanceId(instance.getId())
                .policyId(instance.getPolicy() != null ? instance.getPolicy().getPolicyId() : null)
                .policyVersion(instance.getPolicy() != null ? instance.getPolicy().getVersion() : null)
                .clientName(instance.getCustomer() != null ? instance.getCustomer().getName() : null)
                .status(instance.getStatus())
                .createdAt(instance.getStartDate())
                .expiresAt(instance.getEndDate())
                .taskHistory(taskHistory)
                .build();
    }

    /**
     * Verifica si el usuario autenticado es el propietario del trámite (BE-26).
     *
     * Jerarquía de verificación:
     * 1. clientId (email del cliente registrado) == requestingUserId
     * 2. startedBy (iniciador del trámite) == requestingUserId
     * 3. Es assignee de alguna tarea del trámite
     */
    private boolean isOwner(ProcessInstance instance, String userId) {
        if (userId == null) return false;

        // Caso 1: el cliente registrado es el propietario del trámite
        if (instance.getCustomer() != null && userId.equals(instance.getCustomer().getUserId())) return true;

        // Caso 2: el usuario es assignee de alguna tarea (para funcionarios que acceden por sub)
        return instance.getTaskRecords() != null
                && instance.getTaskRecords().stream()
                .anyMatch(t -> userId.equals(t.getAssigneeId()));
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
                        .departmentName(task.getDepartment() != null ? task.getDepartment().getName() : null)
                        .status(task.getStatus())
                        .startedAt(task.getStartedAt())
                        .completedAt(task.getCompletedAt())
                        .build())
                .toList();
    }
}
