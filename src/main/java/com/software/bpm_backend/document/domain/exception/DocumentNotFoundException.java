package com.software.bpm_backend.document.domain.exception;

/**
 * Excepción lanzada cuando no se encuentra un documento por ID (BE-30).
 */
public class DocumentNotFoundException extends RuntimeException {

    public DocumentNotFoundException(String documentId) {
        super("Documento no encontrado: " + documentId);
    }
}
