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
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Caso de uso: obtener las tareas AVAILABLE para un departamento específico
 * o para todos los departamentos si el usuario es global (admin sin departamentId).
 *
 * Filtra todas las ProcessInstance que tengan al menos un TaskRecord con
 * status=AVAILABLE y:
 *   - departmentId coincidente con el del funcionario (usuario con departamento), o
 *   - cualquier departamento si el caller es un usuario global (departmentId == null).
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
     * Obtiene todas las tareas AVAILABLE para el departamento del funcionario,
     * o todas las tareas de todos los departamentos si el caller es ROLE_ADMIN.
     *
     * @param departmentId ID del departamento (extraído del JWT, no del cliente).
     *                     Puede ser null si el admin no tiene departamento asignado.
     * @param userId       Username del usuario autenticado (para filtrar blockedUserIds).
     * @param isAdmin      true si el caller tiene ROLE_ADMIN — omite el filtro de departamento.
     * @return lista de AvailableTaskResponse — vacía si no hay tareas disponibles
     */
    public List<AvailableTaskResponse> execute(String departmentId, String userId, boolean isAdmin) {
        String normalizedDepartmentId = normalizeDepartmentId(departmentId);

        if (isAdmin) {
            log.info("[TASKS AVAILABLE] Usuario ADMIN '{}' — sin filtro de departamento. "
                    + "Devolviendo todas las tareas AVAILABLE.", userId);
        } else if (normalizedDepartmentId == null) {
            log.warn("[TASKS AVAILABLE] departmentId nulo o inválido para usuario '{}'. "
                    + "Solo ROLE_ADMIN puede operar sin departamento.", userId);
            return List.of();
        }
        // Buscar instancias que tengan al menos un TaskRecord AVAILABLE para este depto
        Criteria elemMatchCriteria = Criteria.where("status").is(TaskStatus.AVAILABLE.name());
        if (!isAdmin && normalizedDepartmentId != null) {
            elemMatchCriteria.and("departmentId").is(normalizedDepartmentId);
        }

        Query query = new Query(
                Criteria.where("taskRecords").elemMatch(elemMatchCriteria)
        );

        List<ProcessInstance> instances = mongoTemplate.find(query, ProcessInstance.class);
        int totalTaskRecords = instances.stream()
                .mapToInt(instance -> instance.getTaskRecords() == null ? 0 : instance.getTaskRecords().size())
                .sum();
        log.info("[TASKS AVAILABLE] Buscando departmentId='{}' | instanciasConAvailable={} | taskRecordsEnInstancias={}",
                normalizedDepartmentId, instances.size(), totalTaskRecords);

        if (instances.isEmpty()) {
            log.info("[TASKS AVAILABLE] Resultado vacío para departmentId='{}' (sin instancias candidatas)",
                    normalizedDepartmentId);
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
                            // ROLE_ADMIN ve todas las tareas sin importar departamento.
                            // ROLE_FUNCIONARIO solo ve las tareas de su propio departamento.
                            && (isAdmin || Objects.equals(normalizedDepartmentId, normalizeDepartmentId(tr.getDepartmentId()))))
                    .filter(tr -> tr.getBlockedUserIds() == null || tr.getBlockedUserIds().stream().noneMatch(userId::equals))
                    .forEach(tr -> result.add(
                            AvailableTaskResponse.builder()
                                    .instanceId(instance.getId())
                                    .taskId(tr.getId())
                                    .taskName(tr.getName() != null ? tr.getName() : "Tarea sin nombre")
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
                                    .actionType(tr.getActionType())
                                    .formSchema(tr.getFormSchema())
                                    .build()
                    ));
        }

        log.debug("Tareas disponibles para dept ID '{}': {}", normalizedDepartmentId, result.size());
        if (result.isEmpty()) {
            log.info("[TASKS AVAILABLE] Resultado vacío para departmentId='{}' pese a instancias candidatas. taskRecordsAnalizados={}",
                    normalizedDepartmentId, totalTaskRecords);
        }
        return result;
    }

    private String normalizeDepartmentId(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith("{") && trimmed.contains("$oid")) {
            int keyIndex = trimmed.indexOf("$oid");
            int colonIndex = trimmed.indexOf(':', keyIndex);
            int firstQuote = trimmed.indexOf('"', colonIndex + 1);
            int secondQuote = trimmed.indexOf('"', firstQuote + 1);
            if (firstQuote > -1 && secondQuote > firstQuote) {
                String oid = trimmed.substring(firstQuote + 1, secondQuote).trim();
                return oid.isEmpty() ? null : oid;
            }
        }
        return trimmed;
    }
}
