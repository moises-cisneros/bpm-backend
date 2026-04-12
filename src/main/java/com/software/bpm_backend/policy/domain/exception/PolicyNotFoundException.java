package com.software.bpm_backend.policy.domain.exception;

/**
 * Lanzada cuando se busca una Policy por ID y no existe en la base de datos.
 * El GlobalExceptionHandler la mapea a HTTP 404.
 */
public class PolicyNotFoundException extends RuntimeException {

    public PolicyNotFoundException(String policyId) {
        super("Política no encontrada con id: " + policyId);
    }
}
