package com.software.bpm_backend.policy.domain.model;

/**
 * Nivel de permiso documental por nodo (BE-31).
 * Determina qué operaciones puede realizar el funcionario asignado a este nodo
 * sobre los documentos del trámite.
 *
 * ARCHITECTURE §Épica 4 — documentPermission en PolicyNode:
 * - NONE        → no puede ver ni modificar documentos
 * - VIEW_ONLY   → solo lectura (descarga con URL firmada)
 * - VIEW_EDIT   → puede ver y subir nuevas versiones
 * - FULL_ACCESS → puede ver, subir y eliminar documentos
 */
public enum DocumentPermission {
    NONE,
    VIEW_ONLY,
    VIEW_EDIT,
    FULL_ACCESS
}
