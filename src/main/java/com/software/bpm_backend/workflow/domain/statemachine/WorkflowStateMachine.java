package com.software.bpm_backend.workflow.domain.statemachine;

import com.software.bpm_backend.policy.domain.model.*;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * Máquina de estados del flujo BPM.
 *
 * Algoritmo al completar tarea (ARCHITECTURE §3.1):
 * 1. Marcar TaskRecord como COMPLETED
 * 2. Obtener aristas cuyo sourceNodeId == taskId
 * 3. Evaluar condición de cada arista
 * 4. Para cada nodo destino elegible: verificar prerrequisitos
 * 5. Si prerrequisitos OK → pasar tarea a AVAILABLE y emitir WebSocket
 * 6. Si todos los TaskRecord están COMPLETED/SKIPPED → cerrar instancia
 *
 * Manejo de ciclos (ARCHITECTURE §3.3): se crea un nuevo TaskRecord con nuevo id.
 * Guard de seguridad: loopCount capádo en MAX_LOOP_COUNT para evitar bucles infinitos.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WorkflowStateMachine {

    /** Cap máximo de iteraciones para evitar bucles infinitos por misconfiguración. */
    private static final int MAX_LOOP_COUNT = 100;

    private final ProcessInstanceRepository instanceRepository;
    private final PolicyRepository policyRepository;
    private final ConditionEvaluator conditionEvaluator;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Completa una tarea y activa las siguientes según el grafo de la política.
     *
     * @param instanceId ID del ProcessInstance
     * @param taskId     ID del TaskRecord a completar
     * @param formData   Datos del formulario enviados por el funcionario
     */
    public void completeTask(String instanceId, String taskId, Map<String, Object> formData) {
        ProcessInstance instance = instanceRepository.findById(instanceId)
                .orElseThrow(() -> new IllegalArgumentException("Instancia no encontrada: " + instanceId));

        String policyId = instance.getPolicy() != null ? instance.getPolicy().getPolicyId() : null;
        if (policyId == null) {
            throw new IllegalArgumentException("La instancia no tiene política asociada");
        }

        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new IllegalArgumentException("Política no encontrada: " + policyId));

        List<TaskRecord> records = instance.getTaskRecords();

        // Paso 1: Marcar la tarea actual como COMPLETED
        TaskRecord currentTask = findTaskRecord(records, taskId)
                .orElseThrow(() -> new IllegalArgumentException("TaskRecord no encontrado: " + taskId));

        currentTask.setStatus(TaskStatus.COMPLETED);
        currentTask.setFormData(formData);
        currentTask.setCompletedAt(Instant.now());

        // Paso 2 y 3: Obtener aristas salientes y evaluar condiciones
        Node currentNode = findNode(policy.getNodes(), currentTask.getNodeId()).orElse(null);

        // --- Lógica de ciclos para nodos DECISION LOOP (CONTEXT.MD §3.B) ---
        if (currentNode != null
                && currentNode.getType() == NodeType.DECISION
                && currentNode.getDecisionType() == DecisionType.LOOP) {
            handleLoopDecision(currentNode, records, policy, instance);
        } else {
            // Flujo estándar: evaluar aristas salientes
            List<Edge> outgoingEdges = policy.getEdges().stream()
                    .filter(edge -> edge.getSourceNodeId().equals(currentTask.getNodeId()))
                    .filter(edge -> conditionEvaluator.evaluate(edge.getCondition(), formData))
                    .toList();

            // Paso 4 y 5: Para cada nodo destino elegible, verificar prerrequisitos
            for (Edge edge : outgoingEdges) {
                String targetNodeId = edge.getTargetNodeId();

                Node targetNode = findNode(policy.getNodes(), targetNodeId).orElse(null);
                if (targetNode == null || targetNode.getType() == NodeType.SWIMLANE) {
                    continue;
                }

                if (prerequisitesMet(targetNode.getPrerequisites(), records)) {
                    activateOrResetTask(records, targetNode, instance, policy);
                }
            }
        }

        // Paso 6: Verificar si la instancia está completa
        boolean allDone = records.stream().allMatch(r ->
                r.getStatus() == TaskStatus.COMPLETED || r.getStatus() == TaskStatus.SKIPPED);

        if (allDone) {
            instance.setStatus(InstanceStatus.COMPLETED);
            log.info("Instancia {} completada.", instanceId);
        }

        instanceRepository.save(instance);
    }

    // -------------------------------------------------------------------------
    // Métodos privados de soporte
    // -------------------------------------------------------------------------

    private Optional<TaskRecord> findTaskRecord(List<TaskRecord> records, String taskId) {
        return records.stream().filter(r -> r.getId().equals(taskId)).findFirst();
    }

    private Optional<Node> findNode(List<Node> nodes, String nodeId) {
        return nodes.stream().filter(n -> n.getId().equals(nodeId)).findFirst();
    }

    /**
     * Verifica si todos los prerrequisitos de un nodo se cumplen.
     * mode=ALL → todos los nodeIds deben estar COMPLETED.
     * mode=ANY → al menos uno debe estar COMPLETED.
     */
    private boolean prerequisitesMet(Prerequisites prerequisites, List<TaskRecord> records) {
        if (prerequisites == null || prerequisites.getNodeIds() == null
                || prerequisites.getNodeIds().isEmpty()) {
            return true;
        }

        List<String> requiredNodeIds = prerequisites.getNodeIds();
        String mode = prerequisites.getMode();

        if ("ALL".equals(mode)) {
            return requiredNodeIds.stream().allMatch(nodeId ->
                    records.stream().anyMatch(r ->
                            r.getNodeId().equals(nodeId) && r.getStatus() == TaskStatus.COMPLETED));
        } else if ("ANY".equals(mode)) {
            return requiredNodeIds.stream().anyMatch(nodeId ->
                    records.stream().anyMatch(r ->
                            r.getNodeId().equals(nodeId) && r.getStatus() == TaskStatus.COMPLETED));
        }

        return false;
    }

    /**
     * Activa un TaskRecord existente o crea uno nuevo si ya hubo iteración previa
     * (manejo de ciclos — ARCHITECTURE §3.3).
     * Emite el evento WebSocket al canal del departamento (usando departmentId).
     */
    private void activateOrResetTask(List<TaskRecord> records, Node targetNode,
                                     ProcessInstance instance, Policy policy) {
        // Buscar el TaskRecord activo para este nodo (el más reciente no completado)
        Optional<TaskRecord> existing = records.stream()
                .filter(r -> r.getNodeId().equals(targetNode.getId())
                        && r.getStatus() != TaskStatus.COMPLETED
                        && r.getStatus() != TaskStatus.SKIPPED)
                .findFirst();

        TaskRecord taskToActivate;

        if (existing.isPresent()) {
            taskToActivate = existing.get();
            taskToActivate.setStatus(TaskStatus.AVAILABLE);
            taskToActivate.setStartedAt(Instant.now());
            taskToActivate.setAssignedAt(null);
            taskToActivate.setAssigneeId(null);
            taskToActivate.setDeadline(calculateDeadline(instance, targetNode.getId(), Instant.now()));
        } else {
            // Ciclo iterativo: crear nuevo TaskRecord con nuevo UUID
            // Hereda el departmentId del Swimlane padre del nodo destino.
            taskToActivate = TaskRecord.builder()
                    .id(UUID.randomUUID().toString())
                    .nodeId(targetNode.getId())
                    .name(targetNode.getLabel() != null ? targetNode.getLabel() : "Acción sin nombre")
                    .department(TaskRecord.DepartmentRef.builder().deptId(normalizeDepartmentId(resolveDepartmentId(targetNode, policy))).build())
                    .status(TaskStatus.AVAILABLE)
                    .startedAt(Instant.now())
                    .deadline(calculateDeadline(instance, targetNode.getId(), Instant.now()))
                    .actionType(targetNode.getActionType() != null ? targetNode.getActionType() : ActionType.FORM)
                    .formSchema(targetNode.getFormSchema() != null ? targetNode.getFormSchema() : new ArrayList<>())
                    .build();
            records.add(taskToActivate);
        }

        String deptIdStr = taskToActivate.getDepartment() != null ? taskToActivate.getDepartment().getDeptId() : null;
        log.info("Tarea {} disponible para departamento ID '{}'.",
                taskToActivate.getId(), deptIdStr);

        // Emitir evento WebSocket al canal del departamento ID (ARCHITECTURE §2.3)
        // El canal usa el departmentId (ObjectId de MongoDB), no el nombre.
        String deptId = taskToActivate.getDepartment() != null ? taskToActivate.getDepartment().getDeptId() : null;
        if (deptId != null && !deptId.isBlank()) {
            String channel = "/topic/tickets/" + deptId;
            messagingTemplate.convertAndSend(channel, Map.of(
                    "taskId",       taskToActivate.getId(),
                    "taskName",     taskToActivate.getName(),
                    "nodeId",       taskToActivate.getNodeId(),
                    "departmentId", deptId,
                    "availableAt",  Instant.now().toString()
            ));
        }
    }

    /**
     * Resuelve el departmentId copiándolo desde el nodo Swimlane padre.
     * Si el nodo no tiene padre, retorna el departmentId del propio nodo.
     * Nunca retorna un nombre de texto — siempre un ObjectId o null.
     */
    private String resolveDepartmentId(Node node, Policy policy) {
        String parentRef = node.getParentId() != null ? node.getParentId() : node.getGroup();
        
        // Caso 1: el nodo tiene padre (o grupo) → leer departmentId del Swimlane padre
        if (parentRef != null) {
            return findNode(policy.getNodes(), parentRef)
                    .map(Node::getDepartmentId)
                    .orElse(null);
        }

        // Caso 2: el propio nodo es un SWIMLANE o tiene departmentId directo
        return node.getDepartmentId();
    }

    private String normalizeDepartmentId(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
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

    /**
     * Maneja la lógica de ciclos para nodos DECISION de tipo LOOP (CONTEXT.MD §3.B).
     *
     * Algoritmo:
     * 1. Buscar las aristas salientes del nodo LOOP.
     * 2. Identificar el enlace "loop-back" (el que apunta a un nodo ya visitado)
     *    y el enlace "exit" (el que avanza hacia adelante).
     * 3. Contar cuántos TaskRecords COMPLETED existen para el nodo destino del loop-back.
     * 4. Si completedCount < loopCount → re-encolar (crear nuevo TaskRecord para loop-back target).
     * 5. Si completedCount >= loopCount → avanzar por el enlace de salida.
     *
     * Guard de seguridad: loopCount se capa en MAX_LOOP_COUNT.
     */
    private void handleLoopDecision(Node decisionNode, List<TaskRecord> records, Policy policy, ProcessInstance instance) {
        int loopCount = decisionNode.getLoopCount() != null
                ? Math.min(decisionNode.getLoopCount(), MAX_LOOP_COUNT)
                : 1;

        List<Edge> outgoingEdges = policy.getEdges().stream()
                .filter(edge -> edge.getSourceNodeId().equals(decisionNode.getId()))
                .toList();

        if (outgoingEdges.size() != 2) {
            log.warn("Nodo LOOP '{}' debe tener exactamente 2 aristas salientes, tiene {}.",
                    decisionNode.getId(), outgoingEdges.size());
            return;
        }

        // Identificar loop-back vs exit: el loop-back es la arista cuyo target ya tiene
        // al menos un TaskRecord previo (nodo ya visitado).
        Edge loopBackEdge = null;
        Edge exitEdge = null;

        for (Edge edge : outgoingEdges) {
            boolean targetAlreadyVisited = records.stream()
                    .anyMatch(r -> r.getNodeId().equals(edge.getTargetNodeId()));
            if (targetAlreadyVisited && loopBackEdge == null) {
                loopBackEdge = edge;
            } else {
                exitEdge = edge;
            }
        }

        // Si no se puede determinar, usar heurística: primera arista = loop-back
        if (loopBackEdge == null || exitEdge == null) {
            loopBackEdge = outgoingEdges.get(0);
            exitEdge = outgoingEdges.get(1);
        }

        // Variables efectivamente finales para uso en lambdas
        final Edge resolvedLoopBackEdge = loopBackEdge;
        final Edge resolvedExitEdge = exitEdge;

        // Contar iteraciones completadas del nodo destino del loop-back
        long completedIterations = records.stream()
                .filter(r -> r.getNodeId().equals(resolvedLoopBackEdge.getTargetNodeId()))
                .filter(r -> r.getStatus() == TaskStatus.COMPLETED)
                .count();

        if (completedIterations < loopCount) {
            // Re-encolar: crear nuevo TaskRecord para el target del loop-back
            Node loopTarget = findNode(policy.getNodes(), resolvedLoopBackEdge.getTargetNodeId()).orElse(null);
            if (loopTarget != null) {
                log.info("LOOP '{}': iteración {}/{}, re-encolando nodo '{}'.",
                        decisionNode.getId(), completedIterations + 1, loopCount, loopTarget.getId());
                activateOrResetTask(records, loopTarget, instance, policy);
            }
        } else {
            // Romper ciclo: avanzar por la arista de salida
            Node exitTarget = findNode(policy.getNodes(), resolvedExitEdge.getTargetNodeId()).orElse(null);
            if (exitTarget != null) {
                log.info("LOOP '{}': ciclo completado ({}/{}), avanzando a nodo '{}'.",
                        decisionNode.getId(), completedIterations, loopCount, exitTarget.getId());
                activateOrResetTask(records, exitTarget, instance, policy);
            }
        }
    }

    private Instant calculateDeadline(ProcessInstance instance, String nodeId, Instant from) {
        // Default to 60 minutes
        return from.plusSeconds(60L * 60L);
    }

}
