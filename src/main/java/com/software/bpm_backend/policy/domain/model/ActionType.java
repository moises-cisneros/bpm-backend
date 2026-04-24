package com.software.bpm_backend.policy.domain.model;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Tipos de acción permitidos para nodos ACTION del grafo BPM.
 *
 * Cada tipo define la estructura del formSchema polimórfico.
 * PROHIBIDO: el valor OTHER fue eliminado intencionalmente.
 * Si MongoDB contiene documentos legacy con "OTHER", el @JsonCreator
 * hace fallback seguro a FORM.
 */
public enum ActionType {
    FORM,
    UPLOAD_DOCUMENT,
    REGISTER_DATA,
    APPROVAL,
    NOTIFICATION;

    /**
     * Deserialización tolerante: acepta variantes y hace fallback a FORM
     * para valores desconocidos o legacy (ej: "OTHER").
     */
    @JsonCreator
    public static ActionType fromValue(String raw) {
        if (raw == null || raw.isBlank()) {
            return FORM;
        }

        String normalized = raw.trim().toUpperCase().replace("-", "_").replace(" ", "_");
        return switch (normalized) {
            case "FORM", "FORMULARIO" -> FORM;
            case "UPLOAD_DOCUMENT", "UPLOADDOC", "DOCUMENT", "DOCUMENTO" -> UPLOAD_DOCUMENT;
            case "REGISTER_DATA", "REGISTER", "REGISTRO_DATOS" -> REGISTER_DATA;
            case "APPROVAL", "APROBACION" -> APPROVAL;
            case "NOTIFICATION", "NOTIFICACION" -> NOTIFICATION;
            default -> FORM;
        };
    }
}
