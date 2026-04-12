package com.software.bpm_backend.ai.dto;

import lombok.Builder;
import lombok.Getter;

/**
 * Proyección de un nodo Swimlane de la política.
 * Construida por AiProxyService a partir de los nodos de tipo SWIMLANE
 * de la política consultada en MongoDB.
 *
 * ARCHITECTURE §5.4 — Spring Boot extrae los departamentos reales
 * de la política e inyecta esta lista en el body de la petición hacia FastAPI.
 * Esto garantiza que el LLM solo genere nodos con departamentos verídicos.
 *
 * AGENTS.md §2.2: @Builder para construcción en el service.
 */
@Getter
@Builder
public class DepartmentDto {

    /** UUID del nodo Swimlane en el grafo de la política */
    private String nodeId;

    /** Nombre del departamento (ej: "Medición", "Comercial") */
    private String departmentName;
}
