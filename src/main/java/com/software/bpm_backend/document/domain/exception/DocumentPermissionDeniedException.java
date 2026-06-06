package com.software.bpm_backend.document.domain.exception;

/**
 * Excepción lanzada cuando el usuario no tiene permiso documental para la operación
 * que intenta realizar en el nodo activo de su tarea (BE-32).
 */
public class DocumentPermissionDeniedException extends RuntimeException {

    public DocumentPermissionDeniedException(String userId, String documentId, String requiredPermission) {
        super("El usuario '" + userId + "' no tiene permiso '" + requiredPermission
                + "' sobre el documento '" + documentId + "' en el nodo activo.");
    }
}
