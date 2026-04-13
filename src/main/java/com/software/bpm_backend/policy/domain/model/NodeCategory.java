package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Categorías visuales UML consumidas por el frontend (GoJS).
 * Se tolera SWIMLANE para compatibilidad con payloads existentes del frontend.
 */
public enum NodeCategory {
    SWIMLANE,
    START,
    END,
    ACTION,
    DECISION,
    PARALLEL;

    @JsonCreator
    public static NodeCategory fromValue(String raw) {
        if (raw == null) {
            return null;
        }
        return NodeCategory.valueOf(raw.trim().toUpperCase());
    }
}