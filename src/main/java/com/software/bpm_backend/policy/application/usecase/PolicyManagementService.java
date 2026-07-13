package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.application.dto.CreatePolicyRequest;
import com.software.bpm_backend.policy.application.dto.PolicyDetailResponse;
import com.software.bpm_backend.policy.application.dto.PolicyLifecycleStatus;
import com.software.bpm_backend.policy.application.dto.PolicyListStatusFilter;
import com.software.bpm_backend.policy.application.dto.PolicyMetricsResponse;
import com.software.bpm_backend.policy.application.dto.PolicyPublishRequest;
import com.software.bpm_backend.policy.application.dto.PolicyPublishResponse;
import com.software.bpm_backend.policy.application.dto.PolicySummaryResponse;
import com.software.bpm_backend.policy.application.dto.UpdatePolicyMetadataRequest;
import com.software.bpm_backend.policy.domain.exception.PolicyDeleteNotAllowedException;
import com.software.bpm_backend.policy.domain.exception.PolicyGraphValidationException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotEditableException;
import com.software.bpm_backend.policy.domain.exception.PolicyNotFoundException;
import com.software.bpm_backend.policy.domain.model.*;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.domain.model.InstanceStatus;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.SystemUser;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.domain.model.UserRole;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import com.software.bpm_backend.workflow.infrastructure.persistence.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PolicyManagementService {

    private final PolicyRepository policyRepository;
    private final ProcessInstanceRepository processInstanceRepository;
    private final PolicyGraphValidatorService policyGraphValidatorService;
    private final UserRepository userRepository;

    public List<PolicySummaryResponse> listPolicies(String rawStatusFilter) {
        PolicyListStatusFilter statusFilter = PolicyListStatusFilter.fromQuery(rawStatusFilter);

        return policyRepository.findAll().stream()
                .map(this::toSummary)
                .filter(policy -> matchesFilter(policy, statusFilter))
                .sorted(Comparator.comparing(PolicySummaryResponse::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public List<PolicySummaryResponse> listDraftPolicies() {
        return policyRepository.findByStatus(PolicyStatus.DRAFT).stream()
                .map(this::toSummary)
                .sorted(Comparator.comparing(PolicySummaryResponse::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public List<PolicySummaryResponse> listSharedPolicies(String email) {
        SystemUser user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            return List.of();
        }
        return policyRepository.findByCollaborationMetadataAllowedEditorsContaining(user.getId()).stream()
                .map(this::toSummary)
                .sorted(Comparator.comparing(PolicySummaryResponse::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public List<PolicySummaryResponse> listMyPolicies(String createdBy) {
        return policyRepository.findByCreatedBy(createdBy).stream()
                .map(this::toSummary)
                .sorted(Comparator.comparing(PolicySummaryResponse::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public PolicyDetailResponse getPolicyById(String policyId) {
        Policy policy = getPolicyOrThrow(policyId);
        normalizeGroupFlags(policy.getNodes());

        return PolicyDetailResponse.builder()
                .id(policy.getId())
                .name(policy.getName())
                .description(policy.getDescription())
                .version(policy.getVersion())
                .status(policy.getStatus())
                .createdBy(policy.getCreatedBy())
                .nodes(policy.getNodes())
                .edges(policy.getEdges())
                .createdAt(policy.getCreatedAt())
                .aiMetadata(policy.getAiMetadata())
                .build();
    }

    public PolicyDetailResponse getDraftPolicyById(String policyId) {
        Policy policy = getPolicyOrThrow(policyId);
        ensureDraft(policy);
        return getPolicyById(policyId);
    }

    public PolicySummaryResponse createDraftPolicy(CreatePolicyRequest request, String createdBy) {
        String normalizedName = normalizeRequiredName(request.getName());
        String normalizedDescription = normalizeOptionalDescription(request.getDescription());

        SystemUser author = userRepository.findByEmail(createdBy)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        CollaborationMetadata.AuthorInfo authorInfo = CollaborationMetadata.AuthorInfo.builder()
                .userId(author.getId())
                .name(author.getFirstName() + " " + author.getLastName())
                .build();

        CollaborationMetadata collabMeta = CollaborationMetadata.builder()
                .allowedEditors(new ArrayList<>(List.of(author.getId())))
                .originalAuthor(authorInfo)
                .collaborators(new ArrayList<>())
                .build();

        Policy policy = Policy.builder()
                .policyGroupId(UUID.randomUUID().toString())
                .name(normalizedName)
                .description(normalizedDescription)
                .status(PolicyStatus.DRAFT)
                .createdBy(createdBy)
                .createdAt(Instant.now())
                .version(1)
                .collaborationMetadata(collabMeta)
                .nodes(new ArrayList<>())
                .edges(new ArrayList<>())
                .build();

        Policy saved = policyRepository.save(policy);
        return toSummary(saved);
    }

    public PolicySummaryResponse updateMetadata(String policyId, UpdatePolicyMetadataRequest request) {
        Policy policy = getPolicyOrThrow(policyId);
        ensureDraft(policy);

        if (request.getName() != null) {
            policy.setName(normalizeRequiredName(request.getName()));
        }

        if (request.getDescription() != null) {
            String normalizedDescription = request.getDescription().trim();
            policy.setDescription(normalizedDescription.isEmpty() ? null : normalizedDescription);
        }

        Policy saved = policyRepository.save(policy);
        return toSummary(saved);
    }

    public void deleteDraftPolicy(String policyId) {
        Policy policy = getPolicyOrThrow(policyId);
        if (!PolicyStatus.DRAFT.equals(policy.getStatus())) {
            throw new PolicyDeleteNotAllowedException(policyId);
        }

        policyRepository.delete(policy);
    }

    public PolicyPublishResponse publishPolicy(String policyId, PolicyPublishRequest request, String publishedBy) {
        Policy policy = getPolicyOrThrow(policyId);
        ensureDraft(policy);

        List<String> errors = policyGraphValidatorService.validate(policy);
        if (!errors.isEmpty()) {
            throw new PolicyGraphValidationException(policyId, errors);
        }

        Instant now = Instant.now();
        Map<String, Integer> slaConfiguration = normalizeSlaConfiguration(request.getSlaConfiguration(), policy);

        // Archivar la versión anterior si existe
        if (policy.getPolicyGroupId() != null) {
            List<Policy> previousVersions = policyRepository.findByPolicyGroupIdAndStatus(policy.getPolicyGroupId(), PolicyStatus.PUBLISHED);
            for (Policy prev : previousVersions) {
                prev.setStatus(PolicyStatus.ARCHIVED);
                policyRepository.save(prev);
            }
        }

        policy.setStatus(PolicyStatus.PUBLISHED);
        
        SystemUser publisher = userRepository.findByEmail(publishedBy).orElse(null);
        if (policy.getCollaborationMetadata() != null) {
            policy.getCollaborationMetadata().setPublishedBy(publisher != null ? publisher.getFirstName() + " " + publisher.getLastName() : publishedBy);
            policy.getCollaborationMetadata().setPublishedAt(now);
        }

        policyRepository.save(policy);
        createInitialProcessInstance(policy, now, slaConfiguration);

        return PolicyPublishResponse.builder()
                .id(policy.getId())
                .status(PolicyLifecycleStatus.PUBLISHED)
                .message("Politica publicada correctamente")
                .build();
    }

    public PolicySummaryResponse clonePolicy(String policyId, String createdBy) {
        Policy original = getPolicyOrThrow(policyId);
        if (original.getStatus() != PolicyStatus.PUBLISHED) {
            throw new IllegalArgumentException("Solo se pueden clonar políticas publicadas.");
        }

        SystemUser cloner = userRepository.findByEmail(createdBy)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        CollaborationMetadata.AuthorInfo clonerInfo = CollaborationMetadata.AuthorInfo.builder()
                .userId(cloner.getId())
                .name(cloner.getFirstName() + " " + cloner.getLastName())
                .build();

        CollaborationMetadata collabMeta = CollaborationMetadata.builder()
                .allowedEditors(new ArrayList<>(List.of(cloner.getId())))
                .originalAuthor(original.getCollaborationMetadata() != null ? original.getCollaborationMetadata().getOriginalAuthor() : clonerInfo)
                .collaborators(new ArrayList<>())
                .build();

        Policy cloned = Policy.builder()
                .policyGroupId(original.getPolicyGroupId())
                .name(original.getName())
                .description(original.getDescription())
                .status(PolicyStatus.DRAFT)
                .createdBy(createdBy)
                .createdAt(Instant.now())
                .version(original.getVersion() + 1)
                .collaborationMetadata(collabMeta)
                .aiMetadata(original.getAiMetadata()) // Clonar metadata IA
                .nodes(original.getNodes() != null ? new ArrayList<>(original.getNodes()) : new ArrayList<>())
                .edges(original.getEdges() != null ? new ArrayList<>(original.getEdges()) : new ArrayList<>())
                .build();

        Policy saved = policyRepository.save(cloned);
        return toSummary(saved);
    }

    public void manageCollaborators(String policyId, List<String> userIdsToAdd, List<String> userIdsToRemove) {
        Policy policy = getPolicyOrThrow(policyId);
        ensureDraft(policy);

        if (policy.getCollaborationMetadata() == null) {
            policy.setCollaborationMetadata(CollaborationMetadata.builder().allowedEditors(new ArrayList<>()).build());
        }
        
        List<String> allowed = policy.getCollaborationMetadata().getAllowedEditors();
        if (allowed == null) {
            allowed = new ArrayList<>();
            policy.getCollaborationMetadata().setAllowedEditors(allowed);
        }

        if (userIdsToAdd != null) {
            for (String uid : userIdsToAdd) {
                SystemUser u = userRepository.findById(uid).orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado: " + uid));
                if (u.getRole() != UserRole.ROLE_ADMIN) {
                    throw new IllegalArgumentException("Solo administradores pueden ser invitados. Usuario: " + uid);
                }
                if (!allowed.contains(uid)) {
                    allowed.add(uid);
                }
            }
        }

        if (userIdsToRemove != null) {
            allowed.removeAll(userIdsToRemove);
        }

        policyRepository.save(policy);
    }

    private boolean matchesFilter(PolicySummaryResponse policy, PolicyListStatusFilter filter) {
        if (filter == null) {
            return true;
        }

        return switch (filter) {
            case DRAFT -> policy.getStatus() == PolicyLifecycleStatus.DRAFT;
            case PUBLISHED -> policy.getStatus() == PolicyLifecycleStatus.PUBLISHED;
            case COMPLETED -> policy.getStatus() == PolicyLifecycleStatus.COMPLETED;
        };
    }

    private PolicySummaryResponse toSummary(Policy policy) {
        long totalInstances = processInstanceRepository.countByPolicyPolicyId(policy.getId());
        long completedInstances = processInstanceRepository.countByPolicyPolicyIdAndStatus(policy.getId(), InstanceStatus.COMPLETED);

        PolicyLifecycleStatus lifecycleStatus;
        PolicyMetricsResponse metrics = null;

        if (PolicyStatus.DRAFT.equals(policy.getStatus())) {
            lifecycleStatus = PolicyLifecycleStatus.DRAFT;
        } else if (completedInstances > 0) {
            lifecycleStatus = PolicyLifecycleStatus.COMPLETED;
            long activeInstances = processInstanceRepository.countByPolicyPolicyIdAndStatus(policy.getId(), InstanceStatus.ACTIVE);
            long cancelledInstances = processInstanceRepository.countByPolicyPolicyIdAndStatus(policy.getId(), InstanceStatus.CANCELLED);

            metrics = PolicyMetricsResponse.builder()
                    .totalInstances(totalInstances)
                    .activeInstances(activeInstances)
                    .completedInstances(completedInstances)
                    .cancelledInstances(cancelledInstances)
                    .build();
        } else {
            lifecycleStatus = PolicyLifecycleStatus.PUBLISHED;
        }

        return PolicySummaryResponse.builder()
                .id(policy.getId())
                .name(policy.getName())
                .description(policy.getDescription())
                .version(policy.getVersion())
                .status(lifecycleStatus)
                .metrics(metrics)
                .build();
    }

    private Policy getPolicyOrThrow(String policyId) {
        return policyRepository.findById(policyId)
                .orElseThrow(() -> {
                    log.warn("[POLICY READ] No se encontró política en MongoDB. policyId='{}'", policyId);
                    return new PolicyNotFoundException(policyId);
                });
    }

    private void normalizeGroupFlags(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }

        for (Node node : nodes) {
            if (node == null) {
                continue;
            }

            boolean isSwimlane = NodeType.SWIMLANE.equals(node.getType())
                    || NodeCategory.SWIMLANE.equals(node.getCategory());

            node.setIsGroup(isSwimlane);
        }
    }

    private Map<String, Integer> normalizeSlaConfiguration(Map<String, Integer> rawSla, Policy policy) {
        Map<String, Integer> normalized = new HashMap<>();
        Map<String, Node> nodesById = new HashMap<>();
        for (Node node : policy.getNodes()) {
            if (node != null && node.getId() != null) {
                nodesById.put(node.getId(), node);
            }
        }

        for (Map.Entry<String, Integer> entry : rawSla.entrySet()) {
            String nodeId = entry.getKey();
            Integer minutes = entry.getValue();
            Node node = nodesById.get(nodeId);
            if (node == null || node.getType() != NodeType.ACTION) {
                continue;
            }
            if (minutes == null || minutes <= 0) {
                throw new IllegalArgumentException("SLA inválido para nodo '" + nodeId + "': debe ser > 0 minutos.");
            }
            normalized.put(nodeId, minutes);
        }

        for (Node node : policy.getNodes()) {
            if (node != null && node.getType() == NodeType.ACTION && !normalized.containsKey(node.getId())) {
                throw new IllegalArgumentException("Falta SLA para nodo ACTION '" + node.getId() + "'.");
            }
        }
        return normalized;
    }

    private long calculateCriticalPathMinutes(Policy policy, Map<String, Integer> slaConfiguration) {
        Map<String, List<String>> adjacency = new HashMap<>();
        for (var edge : policy.getEdges()) {
            adjacency.computeIfAbsent(edge.getSourceNodeId(), ignored -> new ArrayList<>())
                    .add(edge.getTargetNodeId());
        }

        String startNodeId = policy.getNodes().stream()
                .filter(node -> node != null && node.getType() == NodeType.START)
                .map(Node::getId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("La política no tiene nodo START."));

        Map<String, Node> nodesById = new HashMap<>();
        for (Node node : policy.getNodes()) {
            if (node != null && node.getId() != null) {
                nodesById.put(node.getId(), node);
            }
        }

        return dfsLongestPathMinutes(startNodeId, adjacency, nodesById, slaConfiguration, new HashSet<>());
    }

    private long dfsLongestPathMinutes(String nodeId,
                                       Map<String, List<String>> adjacency,
                                       Map<String, Node> nodesById,
                                       Map<String, Integer> slaConfiguration,
                                       Set<String> path) {
        if (!path.add(nodeId)) {
            return 0;
        }

        Node current = nodesById.get(nodeId);
        long nodeCost = 0;
        if (current != null && current.getType() == NodeType.ACTION) {
            nodeCost = slaConfiguration.getOrDefault(nodeId, 0);
        }

        long maxChild = 0;
        for (String target : adjacency.getOrDefault(nodeId, List.of())) {
            maxChild = Math.max(maxChild, dfsLongestPathMinutes(target, adjacency, nodesById, slaConfiguration, path));
        }

        path.remove(nodeId);
        return nodeCost + maxChild;
    }

    private void createInitialProcessInstance(Policy policy,
                                              Instant publishedAt,
                                              Map<String, Integer> slaConfiguration) {
        String startNodeId = policy.getNodes().stream()
                .filter(node -> node != null && node.getType() == NodeType.START)
                .map(Node::getId)
                .findFirst()
                .orElse(null);
        if (startNodeId == null) {
            return;
        }

        Map<String, Node> nodesById = new HashMap<>();
        for (Node node : policy.getNodes()) {
            if (node != null && node.getId() != null) {
                nodesById.put(node.getId(), node);
            }
        }

        Set<String> startConnectedNodes = new HashSet<>();
        for (var edge : policy.getEdges()) {
            if (startNodeId.equals(edge.getSourceNodeId())) {
                startConnectedNodes.add(edge.getTargetNodeId());
            }
        }

        List<TaskRecord> initialTasks = new ArrayList<>();
        for (Node node : policy.getNodes()) {
            if (node == null || node.getType() != NodeType.ACTION) {
                continue;
            }
            int minutes = slaConfiguration.getOrDefault(node.getId(), 60);
            String departmentId = resolveDepartmentId(node, nodesById);
            if (departmentId == null || departmentId.isBlank()) {
                throw new IllegalArgumentException(
                        "Error de Integridad: El nodo ACTION '" + node.getId() +
                                "' no tiene un departmentId válido. Asegúrese de que esté dentro de un Swimlane."
                );
            }

            boolean isInitial = startConnectedNodes.contains(node.getId());
            TaskStatus initialStatus = isInitial ? TaskStatus.AVAILABLE : TaskStatus.PENDING;
            Instant taskDeadline = isInitial ? publishedAt.plusSeconds(minutes * 60L) : null;
            Instant taskStartedAt = isInitial ? publishedAt : null;

            initialTasks.add(TaskRecord.builder()
                    .id(UUID.randomUUID().toString())
                    .nodeId(node.getId())
                    .name(node.getLabel() != null ? node.getLabel() : "Acción sin nombre")
                    .department(TaskRecord.DepartmentRef.builder().deptId(normalizeDepartmentId(departmentId)).build())
                    .status(initialStatus)
                    .startedAt(taskStartedAt)
                    .deadline(taskDeadline)
                    .blockedUserIds(new ArrayList<>())
                    .actionType(node.getActionType() != null ? node.getActionType() : ActionType.FORM)
                    .formSchema(node.getFormSchema() != null ? node.getFormSchema() : new ArrayList<>())
                    .build());
        }

        log.info("[PUBLISH] Instanciando {} tareas para política '{}'. Nodos ACTION totales: {}",
                initialTasks.size(), policy.getId(),
                policy.getNodes().stream().filter(n -> n != null && n.getType() == NodeType.ACTION).count());

        if (initialTasks.isEmpty()) {
            long actionNodes = policy.getNodes().stream()
                    .filter(node -> node != null && node.getType() == NodeType.ACTION)
                    .count();
            throw new IllegalArgumentException(
                    "No se generaron TaskRecord iniciales. Verifica departamentos en nodos ACTION. policyId='"
                            + policy.getId() + "', actionNodes=" + actionNodes);
        }

        long criticalPathMinutes = calculateCriticalPathMinutes(policy, slaConfiguration);
        Instant expectedEndDate = publishedAt.plusSeconds(criticalPathMinutes * 60L);

        ProcessInstance instance = ProcessInstance.builder()
                .policy(ProcessInstance.PolicyRef.builder()
                        .policyId(policy.getId())
                        .policyGroupId(policy.getPolicyGroupId())
                        .version(policy.getVersion())
                        .name(policy.getName())
                        .build())
                .customer(ProcessInstance.CustomerRef.builder()
                        .name("Instancia inicial")
                        .build())
                .status(InstanceStatus.ACTIVE)
                .startDate(publishedAt)
                .endDate(expectedEndDate)
                .taskRecords(initialTasks)
                .documents(new ArrayList<>())
                .build();

        // Eager Provisioning
        policy.getNodes().forEach(n -> {
            if (n != null && n.getTemplateReference() != null) {
                instance.getDocuments().add(ProcessInstance.DocumentRecord.builder()
                        .id(UUID.randomUUID().toString())
                        .fileName(n.getTemplateReference().getFileName())
                        .s3Url(n.getTemplateReference().getS3Url())
                        .uploadedBy("SYSTEM")
                        .uploadedAt(publishedAt)
                        .build());
            }
        });

        processInstanceRepository.save(instance);
    }

    private String resolveDepartmentId(Node node, Map<String, Node> nodesById) {
        String parentRef = node.getParentId() != null ? node.getParentId() : node.getGroup();
        if (parentRef != null) {
            Node parent = nodesById.get(parentRef);
            return parent != null ? parent.getDepartmentId() : null;
        }
        return node.getDepartmentId();
    }

    private void ensureDraft(Policy policy) {
        if (!PolicyStatus.DRAFT.equals(policy.getStatus())) {
            throw new PolicyNotEditableException(policy.getId());
        }
    }

    private String normalizeRequiredName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new IllegalArgumentException("name es requerido");
        }

        return rawName.trim();
    }

    private String normalizeOptionalDescription(String rawDescription) {
        if (rawDescription == null) {
            return null;
        }

        String normalizedDescription = rawDescription.trim();
        return normalizedDescription.isEmpty() ? null : normalizedDescription;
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
}
