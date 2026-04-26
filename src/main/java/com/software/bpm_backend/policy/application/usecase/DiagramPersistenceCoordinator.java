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
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordina persistencia de snapshots de diagrama para evitar ráfagas de escrituras en MongoDB.
 *
 * Estrategia:
 * 1) Coalescing debounce por clave (policyId + sessionId).
 * 2) Dirty checking por hash SHA-256 del snapshot canónico.
 * 3) Throttle mínimo entre persistencias por policy.
 * 4) Backpressure: si hay atraso, se conserva solo el último snapshot por policy.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DiagramPersistenceCoordinator {

    private static final String UNKNOWN_SESSION_ID = "unknown-session";

    private final PolicyRepository policyRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final FormSchemaEnforcer formSchemaEnforcer;

    @Value("${app.diagram.persistence.debounce-ms:1000}")
    private long debounceMs;

    @Value("${app.diagram.persistence.min-interval-ms:2000}")
    private long minPersistIntervalMs;

    private final Map<SessionPolicyKey, PendingUpdate> pendingBySessionAndPolicy = new ConcurrentHashMap<>();
    private final Map<String, PersistEnvelope> latestSnapshotByPolicy = new ConcurrentHashMap<>();
    private final Map<String, PersistState> persistStateByPolicy = new ConcurrentHashMap<>();
    private final AtomicBoolean drainRunning = new AtomicBoolean(false);

    private ScheduledExecutorService debounceScheduler;
    private ExecutorService persistenceExecutor;
    private ObjectMapper canonicalMapper;

    @PostConstruct
    void init() {
        debounceScheduler = Executors.newScheduledThreadPool(1);
        persistenceExecutor = Executors.newSingleThreadExecutor();
        canonicalMapper = objectMapper.copy()
                .configure(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY, true)
                .configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
    }

    @PreDestroy
    void shutdown() {
        if (debounceScheduler != null) {
            debounceScheduler.shutdownNow();
        }
        if (persistenceExecutor != null) {
            persistenceExecutor.shutdownNow();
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

        SessionPolicyKey key = new SessionPolicyKey(policyId, normalizeSessionId(sessionId));
        PersistEnvelope envelope = new PersistEnvelope(
                policyId,
                key.sessionId(),
                actor,
            request.getClientSessionId(),
                nodes,
                edges,
                clearAllRequested,
                incomingHash,
                Instant.now().toEpochMilli());

        pendingBySessionAndPolicy.compute(key, (currentKey, existingPending) -> {
            if (existingPending != null) {
                existingPending.scheduledFlush().cancel(false);
            }

            ScheduledFuture<?> scheduled = debounceScheduler.schedule(
                    () -> flushPending(currentKey),
                    debounceMs,
                    TimeUnit.MILLISECONDS);

            return new PendingUpdate(envelope, scheduled);
        });
    }

    public void clearSession(String sessionId) {
        String normalized = normalizeSessionId(sessionId);
        pendingBySessionAndPolicy.entrySet().removeIf(entry -> {
            boolean matches = entry.getKey().sessionId().equals(normalized);
            if (matches) {
                entry.getValue().scheduledFlush().cancel(false);
            }
            return matches;
        });
    }

    private void flushPending(SessionPolicyKey key) {
        PendingUpdate pending = pendingBySessionAndPolicy.remove(key);
        if (pending == null) {
            return;
        }

        latestSnapshotByPolicy.put(key.policyId(), pending.envelope());
        scheduleDrain();
    }

    private void scheduleDrain() {
        if (!drainRunning.compareAndSet(false, true)) {
            return;
        }

        persistenceExecutor.submit(() -> {
            try {
                drainLoop();
            } finally {
                drainRunning.set(false);
                if (!latestSnapshotByPolicy.isEmpty()) {
                    scheduleDrain();
                }
            }
        });
    }

    private void drainLoop() {
        Map.Entry<String, PersistEnvelope> entry;
        while ((entry = pollLatestSnapshot()) != null) {
            persistEnvelope(entry.getValue());
        }
    }

    private Map.Entry<String, PersistEnvelope> pollLatestSnapshot() {
        String key = latestSnapshotByPolicy.keySet().stream().findFirst().orElse(null);
        if (key == null) {
            return null;
        }

        PersistEnvelope envelope = latestSnapshotByPolicy.remove(key);
        if (envelope == null) {
            return null;
        }

        return Map.entry(key, envelope);
    }

    private void persistEnvelope(PersistEnvelope envelope) {
        Policy policy = policyRepository.findById(envelope.policyId()).orElse(null);
        if (policy == null) {
            log.warn("[STOMP DIAGRAM] Persistencia omitida: policy '{}' no existe.", envelope.policyId());
            return;
        }

        if (PolicyStatus.PUBLISHED.equals(policy.getStatus())) {
            log.warn("[STOMP DIAGRAM] Persistencia omitida: policy '{}' está PUBLISHED.", envelope.policyId());
            return;
        }

        boolean incomingEmpty = isNullOrEmpty(envelope.nodes()) && isNullOrEmpty(envelope.edges());
        boolean persistedHasGraph = !isNullOrEmpty(policy.getNodes()) || !isNullOrEmpty(policy.getEdges());
        if (incomingEmpty && persistedHasGraph && !envelope.clearAllRequested()) {
            log.warn("Warning: Intentando sobreescribir un grafo existente con un payload vacío. " +
                            "Actualización rechazada. policyId='{}', actor='{}', sessionId='{}'",
                    envelope.policyId(), envelope.actor(), envelope.sessionId());
            return;
        }

        String persistedHash = computeGraphHash(policy.getNodes(), policy.getEdges());
        if (envelope.hash().equals(persistedHash)) {
            log.debug("[STOMP DIAGRAM] No-op persistencia omitida. policyId='{}', sessionId='{}', " +
                    "incomingHash='{}', persistedHash='{}', incomingNodes={}, incomingEdges={}, " +
                    "persistedNodes={}, persistedEdges={}, incomingChildren={}, persistedChildren={}",
                envelope.policyId(),
                envelope.sessionId(),
                envelope.hash(),
                persistedHash,
                envelope.nodes().size(),
                envelope.edges().size(),
                policy.getNodes() == null ? 0 : policy.getNodes().size(),
                policy.getEdges() == null ? 0 : policy.getEdges().size(),
                countChildNodes(envelope.nodes()),
                countChildNodes(policy.getNodes()));
            persistStateByPolicy.put(envelope.policyId(), new PersistState(persistedHash, Instant.now().toEpochMilli()));
            return;
        }

        long now = Instant.now().toEpochMilli();
        PersistState state = persistStateByPolicy.get(envelope.policyId());
        if (state != null) {
            long elapsed = now - state.lastPersistedAtMs();
            if (elapsed < minPersistIntervalMs) {
                long delay = minPersistIntervalMs - elapsed;
                latestSnapshotByPolicy.put(envelope.policyId(), envelope);
                debounceScheduler.schedule(this::scheduleDrain, delay, TimeUnit.MILLISECONDS);
                log.debug("[STOMP DIAGRAM] Throttle aplicado para policy '{}'. Reintento en {} ms.",
                        envelope.policyId(), delay);
                return;
            }
        }

        // ── Auditoría de integridad estructural ──────────────────────────────────
        // Un diagrama válido siempre debe contener al menos un START y un END.
        // Si el payload los omite (ej. borrado accidental o bug de sincronización),
        // rechazar la actualización para preservar la integridad en MongoDB.
        boolean hasStart = envelope.nodes().stream()
                .anyMatch(n -> n != null && "START".equalsIgnoreCase(String.valueOf(n.getType())));
        boolean hasEnd = envelope.nodes().stream()
                .anyMatch(n -> n != null && "END".equalsIgnoreCase(String.valueOf(n.getType())));
        if (!hasStart || !hasEnd) {
            log.warn("[DIAGRAM INTEGRITY] Payload rechazado por integridad estructural: " +
                            "falta nodo {} en el diagrama. policyId='{}', actor='{}', " +
                            "incomingNodes={}, incomingEdges={}",
                    !hasStart ? "START" : "END",
                    envelope.policyId(), envelope.actor(),
                    envelope.nodes().size(), envelope.edges().size());
            return;
        }
        // ────────────────────────────────────────────────────────────────────────

        policy.setNodes(envelope.nodes());
        policy.setEdges(envelope.edges());


        // Normalizar formSchema según ActionType antes de persistir (CONTEXT.MD §2)
        formSchemaEnforcer.enforceAll(policy.getNodes());

        Policy saved = policyRepository.save(policy);

        persistStateByPolicy.put(envelope.policyId(), new PersistState(envelope.hash(), now));

        DiagramSnapshotResponse snapshot = DiagramSnapshotResponse.builder()
                .policyId(saved.getId())
            .sessionId(envelope.sessionId())
            .clientSessionId(envelope.clientSessionId())
                .nodes(saved.getNodes())
                .edges(saved.getEdges())
                .build();

        messagingTemplate.convertAndSend("/topic/diagram/" + saved.getId(), snapshot);
        log.info("[STOMP DIAGRAM] Persistencia coalescida aplicada. policyId='{}', actor='{}', sessionId='{}'",
                envelope.policyId(), envelope.actor(), envelope.sessionId());
    }

    private String normalizeSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return UNKNOWN_SESSION_ID;
        }
        return sessionId;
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
            nodes.stream()
                    .sorted(Comparator.comparing(Node::getId,
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .forEach(node -> nodesNode.add(canonicalMapper.valueToTree(node)));

            ArrayNode edgesNode = root.putArray("edges");
            edges.stream()
                    .sorted(Comparator.comparing(Edge::getId,
                            Comparator.nullsLast(String::compareToIgnoreCase)))
                    .forEach(edge -> edgesNode.add(canonicalMapper.valueToTree(edge)));

            byte[] canonicalBytes = canonicalMapper.writeValueAsBytes(root);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonicalBytes));
        } catch (JsonProcessingException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("No se pudo calcular hash canónico del grafo", ex);
        }
    }

    private boolean isNullOrEmpty(List<?> values) {
        return values == null || values.isEmpty();
    }

    private long countChildNodes(List<Node> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            return 0L;
        }

        return nodes.stream()
                .filter(node -> node != null && node.getParentId() != null && !node.getParentId().isBlank())
                .count();
    }

    private record SessionPolicyKey(String policyId, String sessionId) {
    }

    private record PendingUpdate(PersistEnvelope envelope, ScheduledFuture<?> scheduledFlush) {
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

    private record PersistState(String hash, long lastPersistedAtMs) {
    }
}