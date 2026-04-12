package com.software.bpm_backend.ai.dto;

import lombok.Data;

import java.util.List;

/**
 * DTO de respuesta del microservicio FastAPI, propagado tal cual al frontend.
 * Representa los comandos de modificación del diagrama generados por el LLM
 * y una explicación en lenguaje natural.
 *
 * ARCHITECTURE §5.2 — DiagramCommandResponse: commands[], explanation.
 *
 * @Data porque es una clase de recepción (deserialización de JSON de FastAPI).
 */
@Data
public class DiagramCommandResponse {

    /**
     * Lista de comandos de modificación del diagrama.
     * Cada comando es un objeto libre (estructura definida por FastAPI/LLM).
     * Ejemplo: [{"action":"add_node","nodeType":"ACTION","label":"Inspección"}]
     */
    private List<Object> commands;

    /**
     * Explicación en lenguaje natural de lo que hará la IA al ejecutar los comandos.
     * Presentada al admin antes de confirmar los cambios.
     */
    private String explanation;
}
