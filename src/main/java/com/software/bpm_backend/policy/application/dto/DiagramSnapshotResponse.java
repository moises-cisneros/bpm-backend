package com.software.bpm_backend.policy.application.dto;

import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.Node;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * DTO de broadcast emitido a /topic/diagram/{policyId} tras persistir el grafo.
 * Contiene el snapshot completo del grafo para sincronizar todos los clientes.
 *
 * CLAUDE.md §4: Los DTOs de respuesta son clases separadas de los @Document.
 * Nunca exponer el documento Policy directamente en el canal WebSocket.
 */
@Getter
@Builder
public class DiagramSnapshotResponse {

    private String policyId;

    private String sessionId;

    private String clientSessionId;

    private List<Node> nodes;

    private List<Edge> edges;
}
