package com.software.bpm_backend.policy.domain.exception;

/**
 * Error de negocio cuando se intenta eliminar una politica no editable.
 */
public class PolicyDeleteNotAllowedException extends RuntimeException {

    public PolicyDeleteNotAllowedException(String policyId) {
        super("La politica '" + policyId + "' solo puede eliminarse cuando esta en estado DRAFT.");
    }
}
