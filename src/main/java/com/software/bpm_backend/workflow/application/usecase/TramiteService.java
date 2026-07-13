package com.software.bpm_backend.workflow.application.usecase;

import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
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
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

/**
 * Servicio para inicio y gestión de trámites (BE-19/20/21).
 *
 * ARCHITECTURE §Épica 3 — CU-06 Iniciar Trámite:
 * 1. Validar que la política esté PUBLISHED (BE-21).
 * 2. Crear instancia de ProcessInstance con datos iniciales del cliente.
 * 3. Encontrar el nodo START y activar el nodo subsecuente.
 * 4. Emitir evento WebSocket para el departamento de la primera tarea.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TramiteService {

    private final ProcessInstanceRepository processInstanceRepository;
    private final PolicyRepository policyRepository;
    private final SimpMessagingTemplate messagingTemplate;

    /**
     * Inicia un nuevo trámite a partir de una política (BE-19).
     *
     * @param policyId   ID de la política
     * @param clientName Nombre o ID del cliente (para seguimiento)
     * @param clientData Datos iniciales enviados por el cliente
     * @param startedBy  Usuario que inicia el trámite (puede ser el propio cliente o un funcionario)
     * @param clientId   Email del cliente registrado en el sistema (para ownership BE-26). Nulo si externo.
     * @return El trámite creado
     */
    public ProcessInstance initProcess(String policyId, String clientName,
                                       Map<String, Object> clientData,
                                       String startedBy, String clientId) {
        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new IllegalArgumentException("Política no encontrada: " + policyId));

        // BE-21: Validar que la política esté PUBLISHED
        if (!PolicyStatus.PUBLISHED.equals(policy.getStatus())) {
            throw new IllegalArgumentException("Solo se pueden iniciar trámites de políticas en estado PUBLISHED.");
        }

        ProcessInstance instance = ProcessInstance.builder()
                .policy(ProcessInstance.PolicyRef.builder()
                        .policyId(policy.getId())
                        .policyGroupId(policy.getPolicyGroupId())
                        .version(policy.getVersion() != null ? policy.getVersion() : 1)
                        .name(policy.getName())
                        .build())
                .customer(ProcessInstance.CustomerRef.builder()
                        .name(clientName)
                        .userId(clientId)
                        .build())
                .status(InstanceStatus.ACTIVE)
                .startDate(Instant.now())
                .expectedEndDate(Instant.now().plusSeconds(60L * 60L * 24L * 7L))
                .taskRecords(new ArrayList<>())
                .documents(new ArrayList<>())
                .build();

        // BE-XX: Eager Provisioning
        policy.getNodes().forEach(n -> {
            if (n.getTemplateReference() != null) {
                instance.getDocuments().add(ProcessInstance.DocumentRecord.builder()
                        .id(UUID.randomUUID().toString())
                        .fileName(n.getTemplateReference().getFileName())
                        .s3Url(n.getTemplateReference().getS3Url())
                        .uploadedBy("SYSTEM")
                        .uploadedAt(Instant.now())
                        .build());
            }
        });

        // Encontrar nodo START
        Node startNode = policy.getNodes().stream()
                .filter(n -> NodeType.START.equals(n.getType()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("La política no tiene nodo START."));

        // Encontrar el primer nodo de acción (destino de la arista que sale del START)
        String firstTargetNodeId = policy.getEdges().stream()
                .filter(e -> startNode.getId().equals(e.getSourceNodeId()))
                .map(e -> e.getTargetNodeId())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("El nodo START no está conectado a ninguna acción."));

        Node firstNode = policy.getNodes().stream()
                .filter(n -> n.getId().equals(firstTargetNodeId))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Nodo destino del START no encontrado."));

        // Crear primera tarea
        String departmentId = resolveDepartmentId(firstNode, policy);
        TaskRecord firstTask = TaskRecord.builder()
                .id(UUID.randomUUID().toString())
                .nodeId(firstNode.getId())
                .name(firstNode.getLabel() != null ? firstNode.getLabel() : "Primera tarea")
                .department(TaskRecord.DepartmentRef.builder().deptId(departmentId).build())
                .status(TaskStatus.AVAILABLE)
                .startedAt(Instant.now())
                .formData(clientData != null ? clientData : Map.of())
                .build();

        instance.getTaskRecords().add(firstTask);

        ProcessInstance saved = processInstanceRepository.save(instance);
        log.info("[TRAMITE INIT] Trámite '{}' iniciado. Primera tarea '{}' en departamento '{}'",
                saved.getId(), firstTask.getId(), departmentId);

        // Notificar por WebSocket al departamento asignado
        if (departmentId != null) {
            messagingTemplate.convertAndSend("/topic/tickets/" + departmentId, Map.of(
                    "taskId", firstTask.getId(),
                    "taskName", firstTask.getName(),
                    "nodeId", firstTask.getNodeId(),
                    "departmentId", departmentId,
                    "availableAt", Instant.now().toString()
            ));
        }

        return saved;
    }

    private String resolveDepartmentId(Node node, Policy policy) {
        String parentRef = node.getParentId() != null ? node.getParentId() : node.getGroup();
        if (parentRef != null) {
            return policy.getNodes().stream()
                    .filter(n -> n.getId().equals(parentRef))
                    .map(Node::getDepartmentId)
                    .findFirst()
                    .orElse(node.getDepartmentId());
        }
        return node.getDepartmentId();
    }
}
