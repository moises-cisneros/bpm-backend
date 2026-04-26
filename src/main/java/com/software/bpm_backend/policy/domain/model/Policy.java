package com.software.bpm_backend.policy.domain.model;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Colección: policies
 * El grafo (nodos y aristas) se embebe completamente dentro del documento.
 * Regla: @Data PROHIBIDO en @Document. Usar @Getter + @Setter + @Builder.
 *
 * ARCHITECTURE §1.2:
 * - status: DRAFT → editable; PUBLISHED → inmutable (nueva versión para cambios).
 * - Solo el hostAdminId puede publicar (DRAFT → PUBLISHED).
 */
@Document(collection = "policies")
@Getter
@Setter
@Builder
public class Policy {

    @Id
    private String id;

    private String name;

    private String description;

    private PolicyStatus status;

    /** ID del usuario admin dueño de esta política */
    private String hostAdminId;

    private Integer version;

    /** Nodos del grafo (embedidos) — incluye Swimlane, Start, End, Action, Decision */
    private List<Node> nodes;

    /** Aristas del grafo (embedidas) */
    private List<Edge> edges;

    /** Fecha de publicación en UTC. */
    private Instant publishedAt;

    /** Fecha de vencimiento global en UTC para la política. */
    private Instant expiresAt;

    /** Mapa nodeId -> duración SLA en minutos para nodos ACTION. */
    private Map<String, Integer> slaConfiguration;
}
