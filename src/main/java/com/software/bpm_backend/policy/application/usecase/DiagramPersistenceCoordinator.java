package com.software.bpm_backend.policy.application.usecase;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.software.bpm_backend.policy.application.dto.DiagramSnapshotResponse;
import com.software.bpm_backend.policy.application.dto.DiagramUpdateRequest;
import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.Node;
import com.software.bpm_backend.policy.domain.model.Policy;
import com.software.bpm_backend.policy.domain.model.PolicyStatus;
import com.software.bpm_backend.policy.infrastructure.persistence.PolicyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class DiagramPersistenceCoordinator {

    private final PolicyRepository policyRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final FormSchemaEnforcer formSchemaEnforcer;

    @Value("${app.diagram.persistence.debounce-ms:1000}")
    private long debounceMs;

    private final Map<String, PersistEnvelope> pendingByPolicy = new ConcurrentHashMap<>();
    private final Map<String, String> lastPersistedHashByPolicy = new ConcurrentHashMap<>();

    private ScheduledExecutorService scheduler;
    private ObjectMapper canonicalMapper;

    @PostConstruct
    void init() {
        scheduler = Executors.newScheduledThreadPool(1);
        canonicalMapper = objectMapper.copy()
                .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
        
        scheduler.scheduleWithFixedDelay(this::flushAll, debounceMs, debounceMs, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    void shutdown() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    public void enqueueUpdate(String policyId,
                              String sessionId,
                              String actor,
                              DiagramUpdateRequest request) {
        List<Node> nodes = cloneNodes(request.getNodes());
        List<Edge> edges = cloneEdges(request.getEdges());
        boolean clearAllRequested = Boolean.TRUE.equals(request.getIsClearAll());
        String incomingHash = computeGraphHash(nodes, edges);

        PersistEnvelope envelope = new PersistEnvelope(
                policyId,
                sessionId,
                actor,
                request.getClientSessionId(),
                nodes,
                edges,
                clearAllRequested,
                incomingHash,
                Instant.now().toEpochMilli());

        pendingByPolicy.put(policyId, envelope);
    }

    public void clearSession(String sessionId) {
        // En este nuevo modelo, pendingByPolicy usa policyId como clave principal,
        // asi que ignoraremos limpiar por sesion para no descartar cambios concurrentes 
        // de otros usuarios en la misma policy.
    }

    private void flushAll() {
        for (String policyId : pendingByPolicy.keySet()) {
            PersistEnvelope envelope = pendingByPolicy.remove(policyId);
            if (envelope != null) {
                try {
                    persistEnvelope(envelope);
                } catch (Exception e) {
                    log.error("[STOMP DIAGRAM] Error persistiendo policy {}", policyId, e);
                }
            }
        }
    }

    private void persistEnvelope(PersistEnvelope envelope) {
        Policy policy = policyRepository.findById(envelope.policyId()).orElse(null);
        if (policy == null) {
            log.warn("[STOMP DIAGRAM] Persistencia omitida: policy '{}' no existe.", envelope.policyId());
            return;
        }

        if (PolicyStatus.PUBLISHED.equals(policy.getStatus())) {
            log.warn("[STOMP DIAGRAM] Persistencia omitida: policy '{}' esta PUBLISHED.", envelope.policyId());
            return;
        }

        boolean incomingEmpty = isNullOrEmpty(envelope.nodes()) && isNullOrEmpty(envelope.edges());
        boolean persistedHasGraph = !isNullOrEmpty(policy.getNodes()) || !isNullOrEmpty(policy.getEdges());
        if (incomingEmpty && persistedHasGraph && !envelope.clearAllRequested()) {
            log.warn("Warning: Intentando sobreescribir un grafo existente con un payload vacio. " +
                            "Actualizacion rechazada. policyId='{}'", envelope.policyId());
            return;
        }

        String persistedHash = lastPersistedHashByPolicy.computeIfAbsent(envelope.policyId(),
                k -> computeGraphHash(policy.getNodes(), policy.getEdges()));

        if (envelope.hash().equals(persistedHash)) {
            return; // Sin cambios
        }

        policy.setNodes(envelope.nodes());
        policy.setEdges(envelope.edges());

        formSchemaEnforcer.enforceAll(policy.getNodes());

        Policy saved = policyRepository.save(policy);
        String newHash = computeGraphHash(saved.getNodes(), saved.getEdges());
        lastPersistedHashByPolicy.put(saved.getId(), newHash);

        DiagramSnapshotResponse snapshot = DiagramSnapshotResponse.builder()
                .policyId(saved.getId())
                .sessionId(envelope.sessionId())
                .clientSessionId(envelope.clientSessionId())
                .nodes(saved.getNodes())
                .edges(saved.getEdges())
                .build();

        messagingTemplate.convertAndSend("/topic/diagram/" + saved.getId(), snapshot);
        log.info("[STOMP DIAGRAM] Persistencia aplicada. policyId='{}', actor='{}', nodos={}, aristas={}",
                envelope.policyId(), envelope.actor(), saved.getNodes().size(), saved.getEdges().size());
    }

    private List<Node> cloneNodes(List<Node> nodes) {
        if (nodes == null) {
            return List.of();
        }
        return objectMapper.convertValue(nodes,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Node.class));
    }

    private List<Edge> cloneEdges(List<Edge> edges) {
        if (edges == null) {
            return List.of();
        }
        return objectMapper.convertValue(edges,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Edge.class));
    }

    private String computeGraphHash(List<Node> nodes, List<Edge> edges) {
        try {
            ObjectNode root = canonicalMapper.createObjectNode();

            ArrayNode nodesNode = root.putArray("nodes");
            if (nodes != null) {
                nodes.stream()
                        .sorted(Comparator.comparing(Node::getId,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                        .forEach(node -> nodesNode.add(canonicalMapper.valueToTree(node)));
            }

            ArrayNode edgesNode = root.putArray("edges");
            if (edges != null) {
                edges.stream()
                        .sorted(Comparator.comparing(Edge::getId,
                                Comparator.nullsLast(String::compareToIgnoreCase)))
                        .forEach(edge -> edgesNode.add(canonicalMapper.valueToTree(edge)));
            }

            byte[] canonicalBytes = canonicalMapper.writeValueAsBytes(root);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonicalBytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("No se pudo calcular hash canonico del grafo", ex);
        }
    }

    private boolean isNullOrEmpty(List<?> values) {
        return values == null || values.isEmpty();
    }

    private record PersistEnvelope(
            String policyId,
            String sessionId,
            String actor,
            String clientSessionId,
            List<Node> nodes,
            List<Edge> edges,
            boolean clearAllRequested,
            String hash,
            long receivedAtMs) {
    }
}