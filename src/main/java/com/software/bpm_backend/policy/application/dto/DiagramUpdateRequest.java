package com.software.bpm_backend.policy.application.dto;

import com.software.bpm_backend.policy.domain.model.Edge;
import com.software.bpm_backend.policy.domain.model.Node;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * DTO de entrada para el mensaje STOMP en /app/diagram/{policyId}/update.
 * Contiene el grafo completo (snapshot) que el admin desea persistir y
 * difundir a todos los colaboradores.
 *
 * CLAUDE.md §4: Todo DTO de entrada usa jakarta.validation.
 * Se usa @Data porque es un DTO de entrada simple, no un @Document.
 */
@Data
public class DiagramUpdateRequest {

    @NotNull(message = "nodes no puede ser nulo")
    private List<Node> nodes;

    @NotNull(message = "edges no puede ser nulo")
    private List<Edge> edges;

    /**
     * Debe ser true para persistir cambios del Property Panel.
     * Permite ignorar eventos de auto-save (tecleo/cambios intermedios) cuando la UX es guardado manual.
     */
    private Boolean applyChanges;

    /**
     * Debe ser true para autorizar explícitamente un borrado total del grafo.
     * Si viene null/false y el payload está vacío, se bloquea para evitar sobreescritura accidental.
     */
    private Boolean isClearAll;

    /**
     * Identificador de sesión lógica del cliente web para filtrar eco en el frontend.
     * No reemplaza simpSessionId de STOMP; se usa para trazabilidad y anti-rebote UI.
     */
    private String clientSessionId;
}
