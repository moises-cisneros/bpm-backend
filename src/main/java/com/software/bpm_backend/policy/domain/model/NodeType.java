package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Tipos de nodo permitidos en el grafo BPM.
 * Tolerante a mayúsculas/minúsculas y fallback a ACTION para compatibilidad.
 */
public enum NodeType {
    SWIMLANE,
    START,
    END,
    ACTION,
    DECISION,
    PARALLEL;

    @JsonCreator
    public static NodeType fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return ACTION;
        }
        String normalized = raw.trim().toUpperCase();
        try {
            return NodeType.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            // Fallback para tipos legacy o errores del front
            return ACTION;
        }
    }

    @JsonValue
    public String toValue() {
        return name();
    }
}
