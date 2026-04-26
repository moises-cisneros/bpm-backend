package com.software.bpm_backend.policy.application.usecase;

import com.software.bpm_backend.policy.domain.model.ActionType;
import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.DecisionType;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.NodeCategory;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.Policy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class PolicyGraphValidatorService {

    private final FormSchemaEnforcer formSchemaEnforcer;

    public List<String> validate(Policy policy) {
        List<String> errors = new ArrayList<>();

        List<Node> nodes = policy.getNodes() != null ? policy.getNodes() : List.of();
        List<Edge> edges = policy.getEdges() != null ? policy.getEdges() : List.of();

        if (nodes.isEmpty()) {
            errors.add("El grafo debe contener al menos un nodo.");
            return errors;
        }

        Map<String, Node> nodesById = new HashMap<>();
        Set<String> duplicateIds = new HashSet<>();

        for (Node node : nodes) {
            if (node.getId() == null || node.getId().isBlank()) {
                errors.add("Se detecto un nodo sin id.");
                continue;
            }
            if (nodesById.putIfAbsent(node.getId(), node) != null) {
                duplicateIds.add(node.getId());
            }
        }

        for (String duplicateId : duplicateIds) {
            errors.add("El id de nodo '" + duplicateId + "' esta duplicado.");
        }

        Set<String> swimlaneIds = nodesById.values().stream()
                .filter(node -> resolveNodeType(node) == NodeType.SWIMLANE)
                .map(Node::getId)
                .collect(HashSet::new, HashSet::add, HashSet::addAll);

        for (Node node : nodesById.values()) {
            NodeType nodeType = resolveNodeType(node);
            if (nodeType == NodeType.SWIMLANE) {
                continue;
            }

            if (node.getParentId() == null || node.getParentId().isBlank()) {
                errors.add("El nodo '" + node.getId() + "' debe tener parentId apuntando a un SWIMLANE.");
                continue;
            }

            if (!swimlaneIds.contains(node.getParentId())) {
                errors.add("El nodo '" + node.getId() + "' tiene parentId '" + node.getParentId()
                        + "' que no corresponde a un nodo SWIMLANE valido.");
            }
        }

        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, Integer> outDegree = new HashMap<>();
        nodesById.keySet().forEach(nodeId -> {
            inDegree.put(nodeId, 0);
            outDegree.put(nodeId, 0);
        });

        for (Edge edge : edges) {
            String source = edge.getSourceNodeId();
            String target = edge.getTargetNodeId();

            if (source == null || source.isBlank() || !nodesById.containsKey(source)) {
                errors.add("El edge '" + edge.getId() + "' tiene sourceNodeId invalido: '" + source + "'.");
            }
            if (target == null || target.isBlank() || !nodesById.containsKey(target)) {
                errors.add("El edge '" + edge.getId() + "' tiene targetNodeId invalido: '" + target + "'.");
            }

            if (source != null && nodesById.containsKey(source)) {
                outDegree.computeIfPresent(source, (key, value) -> value + 1);
            }
            if (target != null && nodesById.containsKey(target)) {
                inDegree.computeIfPresent(target, (key, value) -> value + 1);
            }
        }

        int startCount = 0;
        int endCount = 0;

        for (Node node : nodesById.values()) {
            String nodeId = node.getId();
            int in = inDegree.getOrDefault(nodeId, 0);
            int out = outDegree.getOrDefault(nodeId, 0);
            NodeType nodeType = resolveNodeType(node);

            if (nodeType == NodeType.START) {
                startCount++;
                if (in != 0 || out != 1) {
                    errors.add("El nodo START '" + nodeId + "' debe tener in-degree=0 y out-degree=1.");
                }
                continue;
            }

            if (nodeType == NodeType.END) {
                endCount++;
                // END acepta múltiples entradas (in >= 1) pero ninguna salida.
                if (in < 1 || out != 0) {
                    errors.add("El nodo END '" + nodeId + "' debe tener al menos una entrada y ninguna salida (out-degree=0).");
                }
                continue;
            }

            if (nodeType == NodeType.DECISION) {
                if (in != 1 || out != 2) {
                    errors.add("El nodo DECISION '" + nodeId + "' debe tener in-degree=1 y out-degree=2.");
                }
                continue;
            }

            if (nodeType == NodeType.PARALLEL) {
                if (in != 1 || out < 1) {
                    errors.add("El nodo PARALLEL '" + nodeId + "' debe tener in-degree=1 y out-degree>=1.");
                }
                continue;
            }

            if (nodeType == NodeType.ACTION) {
                // ACTION acepta múltiples entradas (ej. PARALLEL o múltiples ramas convergentes)
                // pero solo una salida.
                if (in < 1 || out > 1) {
                    errors.add("El nodo ACTION '" + nodeId + "' debe tener al menos una entrada y como máximo una salida (out-degree<=1).");
                }
            }
        }

        if (startCount != 1) {
            errors.add("Debe existir exactamente 1 nodo START. Encontrados: " + startCount + ".");
        }

        if (endCount < 1) {
            errors.add("Debe existir al menos 1 nodo END.");
        }

        validateConditionalDecisionEdges(nodesById, edges, errors);
        validateNodeConfiguration(nodesById.values(), errors);

        return errors;
    }

    private void validateConditionalDecisionEdges(Map<String, Node> nodesById,
                                                  List<Edge> edges,
                                                  List<String> errors) {
        Map<String, Set<String>> normalizedConditionsBySourceNode = new HashMap<>();

        for (Edge edge : edges) {
            if (edge == null || edge.getSourceNodeId() == null || edge.getSourceNodeId().isBlank()) {
                continue;
            }

            String normalizedCondition = normalizeCondition(edge.getLabel(), edge.getCondition());
            if (normalizedCondition == null) {
                continue;
            }

            normalizedConditionsBySourceNode
                    .computeIfAbsent(edge.getSourceNodeId(), key -> new HashSet<>())
                    .add(normalizedCondition);
        }

        for (Node node : nodesById.values()) {
            if (resolveNodeType(node) != NodeType.DECISION || node.getDecisionType() != DecisionType.CONDITIONAL) {
                continue;
            }

            Set<String> conditions = normalizedConditionsBySourceNode
                    .getOrDefault(node.getId(), Set.of());

            if (conditions.size() != 2 || !conditions.contains("SI") || !conditions.contains("NO")) {
                errors.add("El nodo DECISION condicional '" + node.getId()
                        + "' debe tener exactamente dos edges salientes con label/condition='SI' y label/condition='NO'.");
            }
        }
    }

    private void validateNodeConfiguration(Iterable<Node> nodes, List<String> errors) {
        for (Node node : nodes) {
            if (node == null) {
                continue;
            }

            if (resolveNodeType(node) == NodeType.DECISION
                    && node.getDecisionType() == DecisionType.LOOP
                    && (node.getLoopCount() == null || node.getLoopCount() <= 0)) {
                errors.add("El nodo DECISION de tipo LOOP '" + node.getId()
                        + "' debe declarar loopCount > 0.");
            }

            // Validar que nodos ACTION tengan actionType definido (CONTEXT.MD §2)
            if (resolveNodeType(node) == NodeType.ACTION) {
                if (node.getActionType() == null) {
                    errors.add("El nodo ACTION '" + node.getId()
                            + "' debe tener un actionType definido (FORM, UPLOAD_DOCUMENT, REGISTER_DATA, APPROVAL, NOTIFICATION).");
                } else {
                    // Validar coherencia del formSchema según actionType
                    List<String> schemaErrors = formSchemaEnforcer.validate(node);
                    errors.addAll(schemaErrors);
                }
            }
        }
    }

    private String normalizeCondition(String label, String condition) {
        String source = (label != null && !label.isBlank()) ? label : condition;
        if (source == null || source.isBlank()) {
            return null;
        }
        return source.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeCondition(String condition) {
        if (condition == null || condition.isBlank()) {
            return null;
        }
        return condition.trim().toUpperCase(Locale.ROOT);
    }

    private NodeType resolveNodeType(Node node) {
        if (node.getType() != null) {
            return node.getType();
        }

        NodeCategory category = node.getCategory();
        if (category != null) {
            return switch (category) {
                case SWIMLANE -> NodeType.SWIMLANE;
                case START -> NodeType.START;
                case END -> NodeType.END;
                case DECISION -> NodeType.DECISION;
                case PARALLEL -> NodeType.PARALLEL;
                case ACTION -> NodeType.ACTION;
            };
        }

        // Compatibilidad con nodos estandar sin type/category.
        return NodeType.ACTION;
    }
}
