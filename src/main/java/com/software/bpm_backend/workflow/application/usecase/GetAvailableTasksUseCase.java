package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.application.dto.AvailableTaskResponse;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Caso de uso: obtener las tareas AVAILABLE para un departamento específico.
 *
 * Filtra todas las ProcessInstance que tengan al menos un TaskRecord con
 * status=AVAILABLE y departmentId coincidente con el del funcionario.
 *
 * ARCHITECTURE §2.3 — Tablero Pull: "el funcionario NO recibe la tarea automáticamente;
 * solo ve las disponibles y puede reclamarlas con POST /claim".
 *
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 * AGENTS.md §2.5: query compleja con MongoTemplate.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class GetAvailableTasksUseCase {

    private final MongoTemplate mongoTemplate;
    private final PolicyRepository policyRepository;

    /**
     * Obtiene todas las tareas AVAILABLE para el departamento del funcionario.
     *
     * @param departmentId ID del departamento (extraído del JWT, no del cliente)
     * @return lista de AvailableTaskResponse — vacía si no hay tareas disponibles
     */
    public List<AvailableTaskResponse> execute(String departmentId, String userId) {
        // Buscar instancias que tengan al menos un TaskRecord AVAILABLE para este depto
        Query query = new Query(
                Criteria.where("taskRecords").elemMatch(
                        Criteria.where("status").is(TaskStatus.AVAILABLE.name())
                                .and("departmentId").is(departmentId)
                )
        );

        List<ProcessInstance> instances = mongoTemplate.find(query, ProcessInstance.class);

        if (instances.isEmpty()) {
            return List.of();
        }

        // Pre-cargar políticas para resolver el nombre de la política
        List<String> policyIds = instances.stream()
                .map(ProcessInstance::getPolicyId)
                .distinct()
                .toList();

        Map<String, Policy> policyMap = policyRepository.findAllById(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));

        // Proyectar cada TaskRecord AVAILABLE del departamento como un DTO plano
        List<AvailableTaskResponse> result = new ArrayList<>();

        for (ProcessInstance instance : instances) {
            String policyName = policyMap.containsKey(instance.getPolicyId())
                    ? policyMap.get(instance.getPolicyId()).getName()
                    : "Política desconocida";

            instance.getTaskRecords().stream()
                    .filter(tr -> tr.getStatus() == TaskStatus.AVAILABLE
                            && departmentId.equals(tr.getDepartmentId()))
                    .filter(tr -> tr.getBlockedUserIds() == null || tr.getBlockedUserIds().stream().noneMatch(userId::equals))
                    .forEach(tr -> result.add(
                            AvailableTaskResponse.builder()
                                    .instanceId(instance.getId())
                                    .taskId(tr.getId())
                                    .nodeId(tr.getNodeId())
                                    .departmentId(tr.getDepartmentId())
                                    .clientName(instance.getClientName())
                                    .policyName(policyName)
                                    .status(tr.getStatus().name())
                                    .availableAt(tr.getStartedAt() != null
                                            ? tr.getStartedAt().toString()
                                            : null)
                                    .assignedAt(tr.getAssignedAt() != null ? tr.getAssignedAt().toString() : null)
                                    .deadline(tr.getDeadline() != null ? tr.getDeadline().toString() : null)
                                    .blockedUserIds(tr.getBlockedUserIds())
                                    .overdue(tr.getDeadline() != null && Instant.now().isAfter(tr.getDeadline()))
                                    .build()
                    ));
        }

        log.debug("Tareas disponibles para dept ID '{}': {}", departmentId, result.size());
        return result;
    }
}
