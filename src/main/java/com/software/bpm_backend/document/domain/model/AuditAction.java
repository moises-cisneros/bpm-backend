package com.software.bpm_backend.document.domain.model;

/**
 * Tipos de acción registrables en el log de auditoría documental (BE-33).
 * Cada operación sobre un documento genera un registro inmutable.
 */
public enum AuditAction {
    VIEW,
    UPLOAD,
    MODIFY,
    DELETE
}
