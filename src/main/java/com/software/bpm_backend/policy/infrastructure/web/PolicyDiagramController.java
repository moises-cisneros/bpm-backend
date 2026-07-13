package com.software.bpm_backend.policy.infrastructure.web;

import com.software.bpm_backend.policy.application.dto.DiagramUpdateRequest;
import com.software.bpm_backend.policy.application.usecase.DiagramPersistenceCoordinator;
import com.software.bpm_backend.policy.domain.exception.PolicyNotFoundException;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.NodeCategory;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.List;

/**
 * Controller STOMP para la edición colaborativa del diagrama.
 *
 * ARCHITECTURE §2.2 — Canal /topic/diagram/{policyId}:
 * - Receptor del mensaje: /app/diagram/{policyId}/update
 * - Broadcast a: /topic/diagram/{policyId}
 * - Restricción: solo ROLE_ADMIN puede publicar.
 * - Si la política está PUBLISHED → rechazar con PolicyNotEditableException.
 *
 * CLAUDE.md §1: vive en policy/infrastructure/web/ (no en shared/).
 * AGENTS.md §2.1: inyección por constructor con @RequiredArgsConstructor.
 */
@Controller
@RequiredArgsConstructor
@Slf4j
public class PolicyDiagramController {

    private final PolicyRepository policyRepository;
    private final DiagramPersistenceCoordinator diagramPersistenceCoordinator;

    /**
     * Recibe una actualización del grafo de un admin y la difunde a todos los suscriptores.
     *
     * Validaciones:
     * 1. @PreAuthorize garantiza que solo ROLE_ADMIN puede publicar.
     * 2. La política debe existir y estar en estado DRAFT (no PUBLISHED).
     * 3. El emisor debe ser admin — la validación de hostAdminId queda para
     *    una siguiente iteración si se requiere restricción más granular.
     *
     * @param policyId  ID de la política (variable de ruta STOMP)
     * @param request   Payload con nodes + edges (snapshot completo)
     * @param principal Principal STOMP (usuario autenticado)
     */
    @MessageMapping("/diagram/{policyId}/update")
    @PreAuthorize("hasRole('ADMIN')")
    public void updateDiagram(
            @DestinationVariable String policyId,
            @Payload DiagramUpdateRequest request,
            @Header(name = "simpSessionId", required = false) String sessionId,
            Principal principal) {

        String actor = principal != null ? principal.getName() : "unknown";

        if (request == null || request.getNodes() == null || request.getEdges() == null) {
            log.warn("Warning: Payload STOMP inválido. Se requiere snapshot completo con nodes y edges. " +
                    "Actualización rechazada. policyId='{}', actor='{}', sessionId='{}'",
                policyId,
                actor,
                sessionId);
            return;
        }

        if (!Boolean.TRUE.equals(request.getApplyChanges())) {
            log.debug("[STOMP DIAGRAM] Update ignorado por applyChanges=false/null. policyId='{}', actor='{}', sessionId='{}'",
                    policyId,
                    actor,
                    sessionId);
            return;
        }

        normalizeHierarchy(request.getNodes());
        normalizeGeometry(request.getNodes());

        // 1. Verificar que la política existe
        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new PolicyNotFoundException(policyId));

        // 2. Verificar que la política está en DRAFT — PUBLISHED es inmutable
        if (PolicyStatus.PUBLISHED.equals(policy.getStatus())) {
            // Ignorar silenciosamente: estos frames son 'ecos' del pipeline debounce
            // del frontend que llegan después de que el frontend ya desconectó STOMP.
            // Lanzar una excepción aquí solo mancharía los logs con stack traces sin
            // valor operativo. La política sigue siendo inmutable — simplemente no
            // se procesa el payload.
            log.debug("[STOMP DIAGRAM] Update ignorado: política '{}' ya está PUBLISHED. actor='{}', sessionId='{}'",
                    policyId, actor, sessionId);
            return;
        }

        // Escudo anti-sobreescritura: bloquear payload vacío accidental salvo clear-all explícito.
        boolean incomingEmpty = isNullOrEmpty(request.getNodes()) && isNullOrEmpty(request.getEdges());
        boolean persistedHasGraph = !isNullOrEmpty(policy.getNodes()) || !isNullOrEmpty(policy.getEdges());
        boolean clearAllRequested = Boolean.TRUE.equals(request.getIsClearAll());
        if (incomingEmpty && persistedHasGraph && !clearAllRequested) {
            log.warn("Warning: Intentando sobreescribir un grafo existente con un payload vacío. " +
                    "Actualización rechazada. policyId='{}', actor='{}'",
                    policyId, actor);
            return;
        }

        if (hasHierarchyInconsistencies(request.getNodes())) {
            log.warn("Warning: Snapshot inválido por jerarquía inconsistente (group/parentId). " +
                    "Actualización rechazada. policyId='{}', actor='{}', sessionId='{}'",
                policyId,
                actor,
                sessionId);
            return;
        }

        long incomingGroupCount = countNodesWithGroup(request.getNodes());
        long persistedGroupCount = countNodesWithGroup(policy.getNodes());
        long incomingActionCount = countActionNodes(request.getNodes());
        long persistedActionCount = countActionNodes(policy.getNodes());
        long incomingDecisionLoopCount = countDecisionLoopNodes(request.getNodes());
        long persistedDecisionLoopCount = countDecisionLoopNodes(policy.getNodes());
        int incomingNodeCount = request.getNodes() == null ? 0 : request.getNodes().size();
        int persistedNodeCount = policy.getNodes() == null ? 0 : policy.getNodes().size();

        log.info("[STOMP DIAGRAM] Auditoría group. policyId='{}', actor='{}', sessionId='{}', " +
                        "incomingNodes={}, incomingGroupNodes={}, persistedNodes={}, persistedGroupNodes={}",
                policyId,
                        actor,
                sessionId,
                incomingNodeCount,
                incomingGroupCount,
                persistedNodeCount,
                persistedGroupCount);

        log.info("[STOMP DIAGRAM] Auditoría Fase 3. policyId='{}', actor='{}', sessionId='{}', " +
                "incomingActionNodes={}, incomingDecisionLoopNodes={}, " +
                "persistedActionNodes={}, persistedDecisionLoopNodes={}",
            policyId,
            actor,
            sessionId,
            incomingActionCount,
            incomingDecisionLoopCount,
            persistedActionCount,
            persistedDecisionLoopCount);

        // NOTA: Deshabilitada validación agresiva de jerarquía.
        // Impedía limpiar manualmente el canvas (eliminar todas las agrupaciones)
        // porque incomingGroupCount bajaba a 0, causando que los cambios no se guarden.
        /*
        if (incomingNodeCount > 0
                && persistedNodeCount > 0
                && persistedGroupCount > 0
                && incomingGroupCount == 0
                && !clearAllRequested) {
            log.warn("Warning: Posible pérdida de jerarquía detectada (nodes con group). " +
                            "Actualización rechazada. policyId='{}', actor='{}', sessionId='{}', " +
                            "incomingNodes={}, persistedNodes={}, persistedGroupNodes={}",
                    policyId,
                            actor,
                    sessionId,
                    incomingNodeCount,
                    persistedNodeCount,
                    persistedGroupCount);
            return;
        }
        */

        log.debug("[STOMP DIAGRAM] Update recibido. policyId='{}', actor='{}', sessionId='{}', " +
                "nodes={}, edges={}, childNodes={}, clearAll={}",
            policyId,
            actor,
            sessionId,
            request.getNodes() == null ? 0 : request.getNodes().size(),
            request.getEdges() == null ? 0 : request.getEdges().size(),
            countChildNodes(request.getNodes()),
            clearAllRequested);

        // 3. Encolar persistencia coalescida (debounce + throttle + dirty checking)
        diagramPersistenceCoordinator.enqueueUpdate(policyId, sessionId, actor, request);
    }

    private boolean isNullOrEmpty(List<?> value) {
        return value == null || value.isEmpty();
    }

    private long countChildNodes(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return 0L;
        }

        return nodes.stream()
                .filter(node -> node != null && node.getParentId() != null && !node.getParentId().isBlank())
                .count();
    }

    private long countNodesWithGroup(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return 0L;
        }

        return nodes.stream()
                .filter(node -> node != null && node.getGroup() != null && !node.getGroup().isBlank())
                .count();
    }

    private long countActionNodes(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return 0L;
        }

        return nodes.stream()
                .filter(this::isActionNode)
                .count();
    }

    private long countDecisionLoopNodes(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return 0L;
        }

        return nodes.stream()
                .filter(this::isDecisionNode)
                .filter(node -> node.getLoopCount() != null && node.getLoopCount() > 0)
                .count();
    }

    private boolean isActionNode(Node node) {
        if (node == null) {
            return false;
        }

        return NodeType.ACTION.equals(node.getType()) || NodeCategory.ACTION.equals(node.getCategory());
    }

    private boolean isDecisionNode(Node node) {
        if (node == null) {
            return false;
        }

        return NodeType.DECISION.equals(node.getType()) || NodeCategory.DECISION.equals(node.getCategory());
    }

    private boolean hasHierarchyInconsistencies(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return false;
        }

        return nodes.stream().anyMatch(node -> {
            if (node == null) {
                return false;
            }

            boolean hasGroup = node.getGroup() != null && !node.getGroup().isBlank();
            boolean hasParent = node.getParentId() != null && !node.getParentId().isBlank();

            if (isSwimlane(node)) {
                return hasParent;
            }

            if (hasGroup && hasParent) {
                return !node.getGroup().equals(node.getParentId());
            }

            // Se admite que llegue solo uno de los campos en nodos no swimlane;
            // normalizeHierarchy() lo sincroniza antes de persistir.
            if (hasGroup ^ hasParent) {
                return false;
            }

            return false;
        });
    }

    private void normalizeHierarchy(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }

        for (Node node : nodes) {
            if (node == null) {
                continue;
            }

            if (isSwimlane(node)) {
                node.setParentId(null);
                node.setIsGroup(true);
                continue;
            }

            node.setIsGroup(false);

            String group = sanitize(node.getGroup());
            String parentId = sanitize(node.getParentId());

            if (group != null && parentId == null) {
                node.setParentId(group);
                continue;
            }

            if (parentId != null && group == null) {
                node.setGroup(parentId);
            }
        }
    }

    private void normalizeGeometry(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return;
        }

        for (Node node : nodes) {
            if (node == null) {
                continue;
            }

            syncSizeAndDimensions(node);
        }
    }

    private void syncSizeAndDimensions(Node node) {
        String size = sanitize(node.getSize());

        if (size != null) {
            String[] parts = size.split("\\s+");
            if (parts.length == 2) {
                Double parsedWidth = parsePositiveDouble(parts[0]);
                Double parsedHeight = parsePositiveDouble(parts[1]);

                if (parsedWidth != null && node.getWidth() == null) {
                    node.setWidth(parsedWidth);
                }
                if (parsedHeight != null && node.getHeight() == null) {
                    node.setHeight(parsedHeight);
                }
            }
        }

        if (node.getWidth() != null && node.getHeight() != null) {
            node.setSize(formatSize(node.getWidth(), node.getHeight()));
        }
    }

    private Double parsePositiveDouble(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        try {
            double parsed = Double.parseDouble(raw.trim());
            if (parsed <= 0d) {
                return null;
            }
            return parsed;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String formatSize(Double width, Double height) {
        if (width == null || height == null) {
            return null;
        }
        return normalizeNumber(width) + " " + normalizeNumber(height);
    }

    private String normalizeNumber(Double value) {
        if (value == null) {
            return "0";
        }

        if (Math.floor(value) == value) {
            return String.valueOf(value.longValue());
        }
        return String.valueOf(value);
    }

    private boolean isSwimlane(Node node) {
        return NodeType.SWIMLANE.equals(node.getType()) || NodeCategory.SWIMLANE.equals(node.getCategory());
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }
}
