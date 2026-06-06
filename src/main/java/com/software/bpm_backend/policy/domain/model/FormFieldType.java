package com.software.bpm_backend.policy.domain.model;

/**
 * Tipos de campo del formulario dinámico de un nodo ACTION (BE-17).
 * ARCHITECTURE §Épica 2 — campos válidos para formSchema de nodo.
 *
 * Mantiene compatibilidad con valores legacy (DROPDOWN, CHECKBOX, CHECKLIST, FILE)
 * e incorpora los tipos requeridos: TEXT, NUMBER, DATE, BOOLEAN, SELECT, IMAGE, SIGNATURE.
 */
public enum FormFieldType {
    TEXT,
    NUMBER,
    DATE,
    BOOLEAN,
    SELECT,
    IMAGE,
    SIGNATURE,
    // Legacy — mantenidos para compatibilidad con documentos ya persistidos
    DROPDOWN,
    CHECKBOX,
    CHECKLIST,
    FILE
}
