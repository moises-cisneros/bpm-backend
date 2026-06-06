package com.software.bpm_backend.mcp.application;

import com.software.bpm_backend.policy.application.usecase.NodeFormSchemaService;
import com.software.bpm_backend.policy.domain.model.FormFieldSchema;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.domain.model.NodeType;
import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import com.software.bpm_backend.workflow.domain.model.ProcessInstance;
import com.software.bpm_backend.workflow.domain.model.TaskRecord;
import com.software.bpm_backend.workflow.domain.model.TaskStatus;
import com.software.bpm_backend.workflow.infrastructure.persistence.ProcessInstanceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Servicio de ejecución de herramientas MCP expuestas al AI Service (BE-10/11/18/37/38, ADR-005).
 *
 * ARCHITECTURE §7 — Tools disponibles:
 * - apply_diagram_operation  → Operaciones sobre el diagrama (BE-10)
 * - get_form_schema          → Schema del formulario de un nodo (BE-11/18)
 * - get_policies_catalog     → Listado de políticas publicadas (BE-38)
 * - execute_mongo_query      → Aggregation de solo lectura (BE-37)
 * - get_process_instance     → Estado de un trámite
 * - get_active_tasks_for_user → Tareas activas de un usuario
 *
 * SEGURIDAD execute_mongo_query: Solo se permiten etapas de lectura.
 * Cualquier intento de escritura ($merge, $out, $replaceWith) es rechazado con HTTP 403.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class McpToolService {

    private static final Set<String> READONLY_STAGES = Set.of(
            "$match", "$group", "$sort", "$project", "$lookup",
            "$unwind", "$limit", "$skip", "$count", "$facet",
            "$bucket", "$bucketAuto", "$sortByCount", "$addFields",
            "$set", "$replaceRoot");

    private static final Set<String> FORBIDDEN_STAGES = Set.of(
            "$merge", "$out", "$indexStats");

    private final PolicyRepository policyRepository;
    private final ProcessInstanceRepository processInstanceRepository;
    private final NodeFormSchemaService nodeFormSchemaService;
    private final MongoTemplate mongoTemplate;

    /**
     * Despacha la ejecución al método correspondiente según el nombre de la herramienta.
     */
    public Object execute(String toolName, Map<String, Object> params) {
        return switch (toolName) {
            case "apply_diagram_operation" -> applyDiagramOperation(params);
            case "get_form_schema" -> getFormSchema(params);
            case "get_policies_catalog" -> getPoliciesCatalog(params);
            case "execute_mongo_query" -> executeMongoQuery(params);
            case "get_process_instance" -> getProcessInstance(params);
            case "get_active_tasks_for_user" -> getActiveTasksForUser(params);
            default -> throw new IllegalArgumentException(
                    "Herramienta MCP desconocida: '" + toolName
                            + "'. Tools disponibles: apply_diagram_operation, get_form_schema, "
                            + "get_policies_catalog, execute_mongo_query, get_process_instance, "
                            + "get_active_tasks_for_user");
        };
    }

    /**
     * Aplica una operación de IA al diagrama de una política DRAFT (BE-10).
     *
     * Operaciones soportadas:
     * - add_node: { operation: "add_node", policyId, node: {...} }
     * - connect_nodes: { operation: "connect_nodes", policyId, edge: {...} }
     * - set_condition: { operation: "set_condition", policyId, edgeId, condition }
     *
     * @param params Mapa con policyId, operation y datos específicos de la operación
     * @return Map con success:true y updatedPolicy o error message
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> applyDiagramOperation(Map<String, Object> params) {
        String policyId = requireString(params, "policyId");
        String operation = requireString(params, "operation");

        Policy policy = policyRepository.findById(policyId)
                .orElseThrow(() -> new IllegalArgumentException("Política no encontrada: " + policyId));

        if (!PolicyStatus.DRAFT.equals(policy.getStatus())) {
            throw new IllegalArgumentException(
                    "La política '" + policyId + "' es PUBLISHED y no puede modificarse. "
                            + "Crea una nueva versión DRAFT para editar.");
        }

        if (policy.getNodes() == null) policy.setNodes(new ArrayList<>());
        if (policy.getEdges() == null) policy.setEdges(new ArrayList<>());

        switch (operation) {
            case "add_node" -> {
                Map<String, Object> nodeData = requireMap(params, "node");
                Node newNode = Node.builder()
                        .id(nodeData.getOrDefault("id", UUID.randomUUID().toString()).toString())
                        .label(nodeData.getOrDefault("label", "Nuevo nodo").toString())
                        .type(parseNodeType(nodeData.getOrDefault("type", "ACTION").toString()))
                        .departmentId(nodeData.containsKey("departmentId")
                                ? nodeData.get("departmentId").toString() : null)
                        .parentId(nodeData.containsKey("parentId")
                                ? nodeData.get("parentId").toString() : null)
                        .build();

                if (policy.getNodes().size() >= 150) {
                    throw new IllegalArgumentException(
                            "La política ha alcanzado el límite de 150 nodos (ADR-001).");
                }

                policy.getNodes().add(newNode);
                log.info("[MCP apply_diagram_operation] add_node. policyId='{}', nodeId='{}'",
                        policyId, newNode.getId());
            }
            case "connect_nodes" -> {
                Map<String, Object> edgeData = requireMap(params, "edge");
                Edge newEdge = Edge.builder()
                        .id(edgeData.getOrDefault("id", UUID.randomUUID().toString()).toString())
                        .sourceNodeId(requireString(edgeData, "sourceNodeId"))
                        .targetNodeId(requireString(edgeData, "targetNodeId"))
                        .condition(edgeData.containsKey("condition")
                                ? edgeData.get("condition").toString() : null)
                        .label(edgeData.containsKey("label")
                                ? edgeData.get("label").toString() : null)
                        .build();
                policy.getEdges().add(newEdge);
                log.info("[MCP apply_diagram_operation] connect_nodes. policyId='{}', edgeId='{}'",
                        policyId, newEdge.getId());
            }
            case "set_condition" -> {
                String edgeId = requireString(params, "edgeId");
                String condition = params.containsKey("condition")
                        ? params.get("condition").toString() : null;
                policy.getEdges().stream()
                        .filter(e -> e != null && e.getId().equals(edgeId))
                        .findFirst()
                        .ifPresent(edge -> edge.setCondition(condition));
                log.info("[MCP apply_diagram_operation] set_condition. policyId='{}', edgeId='{}'",
                        policyId, edgeId);
            }
            default -> throw new IllegalArgumentException(
                    "Operación desconocida: '" + operation
                            + "'. Operaciones válidas: add_node, connect_nodes, set_condition");
        }

        Policy saved = policyRepository.save(policy);
        return Map.of("success", true, "updatedPolicy", Map.of(
                "id", saved.getId(),
                "status", saved.getStatus(),
                "nodeCount", saved.getNodes().size(),
                "edgeCount", saved.getEdges().size()));
    }

    /**
     * Retorna el schema del formulario de un nodo (BE-11/18).
     *
     * @param params { policyId: "...", nodeId: "..." }
     * @return Lista de FormFieldSchema del nodo
     */
    private List<FormFieldSchema> getFormSchema(Map<String, Object> params) {
        String policyId = requireString(params, "policyId");
        String nodeId = requireString(params, "nodeId");
        return nodeFormSchemaService.getFormSchema(policyId, nodeId);
    }

    /**
     * Lista todas las políticas publicadas para contexto del LLM (BE-38).
     *
     * @param params { page: 0, size: 20 } (opcionales)
     * @return Lista de resúmenes de políticas PUBLISHED
     */
    private List<Map<String, Object>> getPoliciesCatalog(Map<String, Object> params) {
        List<Policy> published = policyRepository.findByStatus(PolicyStatus.PUBLISHED);
        return published.stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(),
                        "name", p.getName(),
                        "description", p.getDescription() != null ? p.getDescription() : "",
                        "status", p.getStatus().name(),
                        "version", p.getVersion() != null ? p.getVersion() : 1))
                .toList();
    }

    /**
     * Ejecuta una aggregation MongoDB de solo lectura (BE-37).
     *
     * SEGURIDAD: Valida que el pipeline solo contenga etapas de lectura.
     * Rechaza: $merge, $out, $indexStats — que podrían modificar datos.
     *
     * @param params { collection: "process_instances", pipeline: [...] }
     * @return Lista de documentos resultantes de la aggregation
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> executeMongoQuery(Map<String, Object> params) {
        String collection = params.containsKey("collection")
                ? params.get("collection").toString()
                : "process_instances";

        Object pipelineRaw = params.get("pipeline");
        if (!(pipelineRaw instanceof List<?> rawList)) {
            throw new IllegalArgumentException(
                    "El parámetro 'pipeline' debe ser un array JSON de etapas de aggregation.");
        }

        List<Map<String, Object>> pipeline = rawList.stream()
                .filter(item -> item instanceof Map)
                .map(item -> (Map<String, Object>) item)
                .toList();

        // BE-37: Validar que todas las etapas sean de solo lectura
        for (Map<String, Object> stage : pipeline) {
            for (String stageKey : stage.keySet()) {
                if (FORBIDDEN_STAGES.contains(stageKey)) {
                    throw new IllegalArgumentException(
                            "Etapa de escritura prohibida en execute_mongo_query: '" + stageKey
                                    + "'. Solo se permiten etapas de lectura: $match, $group, $sort, "
                                    + "$project, $lookup, $unwind, $limit, $skip, $count.");
                }
                if (!READONLY_STAGES.contains(stageKey)) {
                    log.warn("[MCP execute_mongo_query] Etapa desconocida detectada: '{}'. "
                            + "Bloqueada por política de seguridad.", stageKey);
                    throw new IllegalArgumentException(
                            "Etapa no permitida: '" + stageKey
                                    + "'. Solo se permiten etapas de lectura.");
                }
            }
        }

        if (pipeline.isEmpty()) {
            return List.of();
        }

        // Construir aggregation dinámica con MongoTemplate
        List<org.bson.Document> bsonPipeline = pipeline.stream()
                .map(stage -> new org.bson.Document(stage))
                .toList();

        List<org.bson.Document> results = mongoTemplate.getDb()
                .getCollection(collection)
                .aggregate(bsonPipeline, org.bson.Document.class)
                .into(new ArrayList<>());

        log.info("[MCP execute_mongo_query] Ejecutado. collection='{}', stages={}, results={}",
                collection, pipeline.size(), results.size());

        return results.stream()
                .map(doc -> (Map<String, Object>) new HashMap<>(doc))
                .toList();
    }

    /**
     * Retorna el estado completo de un trámite.
     *
     * @param params { processId: "..." }
     */
    private ProcessInstance getProcessInstance(Map<String, Object> params) {
        String processId = requireString(params, "processId");
        return processInstanceRepository.findById(processId)
                .orElseThrow(() -> new IllegalArgumentException("Trámite no encontrado: " + processId));
    }

    /**
     * Retorna las tareas activas de un funcionario.
     *
     * @param params { userId: "..." }
     */
    private List<TaskRecord> getActiveTasksForUser(Map<String, Object> params) {
        String userId = requireString(params, "userId");
        return processInstanceRepository.findAll().stream()
                .filter(inst -> inst.getTaskRecords() != null)
                .flatMap(inst -> inst.getTaskRecords().stream())
                .filter(task -> userId.equals(task.getAssigneeId())
                        && task.getStatus() == TaskStatus.IN_PROGRESS)
                .toList();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private String requireString(Map<String, Object> params, String key) {
        Object value = params.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalArgumentException("Parámetro requerido ausente: '" + key + "'");
        }
        return value.toString();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> requireMap(Map<String, Object> params, String key) {
        Object value = params.get(key);
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException("Parámetro '" + key + "' debe ser un objeto JSON.");
        }
        return (Map<String, Object>) value;
    }

    private NodeType parseNodeType(String type) {
        try {
            return NodeType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            return NodeType.ACTION;
        }
    }
}
