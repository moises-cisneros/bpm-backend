package com.software.bpm_backend.ai.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * DTO enriquecido que Spring Boot envía al microservicio FastAPI.
 * Es el body que sale hacia POST http://ai-service:8000/diagram/command.
 *
 * Diferencia clave vs AiDiagramCommandRequest:
 * - Incluye currentDiagramJson  (snapshot JSON del grafo actual de la política)
 * - Incluye availableDepartments (inyectados desde MongoDB, NO del frontend)
 *
 * ARCHITECTURE §5.4 — La inyección la hace AiProxyService antes de reenviar.
 * AGENTS.md §2.2: @Builder para construcción en el service.
 */
@Getter
@Builder
public class FastApiDiagramCommandRequest {

    /** Instrucción en lenguaje natural del admin para modificar el diagrama */
    private String prompt;

    /** ID de la política sobre la que se genera el comando */
    private String policyId;

    /**
     * Representación JSON del grafo actual (nodes + edges) de la política.
     * Extraído de MongoDB por AiProxyService — el cliente no lo envía.
     */
    private String currentDiagramJson;

    /**
     * Lista de departamentos válidos extraída de los nodos Swimlane de la política.
     * Inyectada por AiProxyService — el cliente no la envía.
     * Solo existe si la política tiene Swimlanes; puede ser vacía si el
     * admin aún no ha definido departamentos.
     */
    private List<DepartmentDto> availableDepartments;
}
